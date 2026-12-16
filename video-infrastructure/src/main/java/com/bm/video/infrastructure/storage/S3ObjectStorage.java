package com.bm.video.infrastructure.storage;

import com.bm.video.application.port.ObjectStorage;
import com.bm.video.application.port.StoredPart;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.config.StorageSettings;
import com.bm.video.application.service.ConfigApplicationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * S3 兼容对象存储适配器（默认本地 RustFS）。
 * 运行时配置来自 SQLite，配置界面保存后客户端自动重建，无需重启。
 */
public final class S3ObjectStorage implements ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);

    private final Supplier<AppConfig> configSupplier;
    private volatile Holder holder;
    private volatile String corsAppliedFor;

    public S3ObjectStorage(ConfigApplicationService configService) {
        this.configSupplier = configService::snapshot;
    }

    private Holder holder() {
        StorageSettings settings = configSupplier.get().getStorage();
        String fingerprint = String.join("|", settings.getEndpoint(), settings.getRegion(),
                settings.getBucket(), settings.getAccessKey(), settings.getSecretKey(),
                String.valueOf(settings.isPathStyleAccess()), settings.getPublicBaseUrl(),
                String.valueOf(settings.getPresignExpirySeconds()));
        Holder current = holder;
        if (current != null && current.fingerprint.equals(fingerprint)) return current;
        synchronized (this) {
            if (holder == null || !holder.fingerprint.equals(fingerprint)) {
                if (holder != null) holder.close();
                holder = new Holder(fingerprint, settings);
                log.info("S3 client rebuilt: endpoint={} bucket={} pathStyle={}",
                        settings.getEndpoint(), settings.getBucket(), settings.isPathStyleAccess());
            }
            return holder;
        }
    }

    @Override
    public String createMultipartUpload(String key, String contentType) {
        Holder h = holder();
        CreateMultipartUploadResponse response = h.client.createMultipartUpload(
                CreateMultipartUploadRequest.builder().bucket(h.settings.getBucket()).key(key)
                        .contentType(contentType == null ? "application/octet-stream" : contentType).build());
        return response.uploadId();
    }

    @Override
    public List<StoredPart> listParts(String key, String uploadId) {
        Holder h = holder();
        List<StoredPart> parts = new ArrayList<>();
        Integer marker = null;
        do {
            ListPartsRequest.Builder builder = ListPartsRequest.builder()
                    .bucket(h.settings.getBucket()).key(key).uploadId(uploadId).maxParts(1000);
            if (marker != null) builder.partNumberMarker(marker);
            ListPartsResponse response = h.client.listParts(builder.build());
            response.parts().forEach(p -> parts.add(new StoredPart(p.partNumber(), p.eTag(), p.size())));
            marker = response.isTruncated() ? response.nextPartNumberMarker() : null;
        } while (marker != null);
        return parts;
    }

    @Override
    public StoredPart uploadPart(String key, String uploadId, int partNumber, byte[] data) {
        Holder h = holder();
        UploadPartResponse response = h.client.uploadPart(
                UploadPartRequest.builder().bucket(h.settings.getBucket()).key(key)
                        .uploadId(uploadId).partNumber(partNumber).contentLength((long) data.length).build(),
                RequestBody.fromBytes(data));
        return new StoredPart(partNumber, response.eTag(), data.length);
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, List<StoredPart> parts) {
        Holder h = holder();
        CompletedMultipartUpload multipart = CompletedMultipartUpload.builder()
                .parts(parts.stream().map(p -> CompletedPart.builder()
                        .partNumber(p.partNumber()).eTag(p.etag()).build()).toList())
                .build();
        h.client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(h.settings.getBucket()).key(key).uploadId(uploadId)
                .multipartUpload(multipart).build());
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        Holder h = holder();
        h.client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                .bucket(h.settings.getBucket()).key(key).uploadId(uploadId).build());
    }

    @Override
    public void putObject(String key, Path file, String contentType) {
        Holder h = holder();
        h.client.putObject(PutObjectRequest.builder().bucket(h.settings.getBucket()).key(key)
                .contentType(contentType == null ? "application/octet-stream" : contentType).build(),
                RequestBody.fromFile(file));
    }

    @Override
    public void putObject(String key, byte[] bytes, String contentType) {
        Holder h = holder();
        h.client.putObject(PutObjectRequest.builder().bucket(h.settings.getBucket()).key(key)
                .contentType(contentType == null ? "application/octet-stream" : contentType).build(),
                RequestBody.fromBytes(bytes));
    }

    @Override
    public InputStream getObject(String key) {
        Holder h = holder();
        return h.client.getObject(GetObjectRequest.builder()
                .bucket(h.settings.getBucket()).key(key).build());
    }

    @Override
    public void downloadToFile(String key, Path target) {
        try (InputStream in = getObject(key)) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            throw new IllegalStateException("下载对象失败: " + key, e);
        }
    }

    @Override
    public boolean exists(String key) {
        Holder h = holder();
        try {
            h.client.headObject(HeadObjectRequest.builder().bucket(h.settings.getBucket()).key(key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return false;
            throw e;
        }
    }

    @Override
    public void deleteObject(String key) {
        Holder h = holder();
        h.client.deleteObject(DeleteObjectRequest.builder().bucket(h.settings.getBucket()).key(key).build());
    }

    @Override
    public String downloadUrl(String key) {
        // 源视频预览等场景始终用预签名（配置地址 + 临时 token），私有桶无需后端中转
        return presignedUrl(key);
    }

    @Override
    public String presignedUrl(String key) {
        Holder h = holder();
        ensureCors(h);
        StorageSettings settings = h.settings;
        return h.presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(settings.getPresignExpirySeconds()))
                .getObjectRequest(GetObjectRequest.builder().bucket(settings.getBucket()).key(key).build())
                .build()).url().toString();
    }

    @Override
    public String playbackUrl(String key) {
        Holder h = holder();
        StorageSettings settings = h.settings;
        if (settings.getDownloadMode() == com.bm.video.domain.model.config.DownloadMode.PUBLIC) {
            String base = settings.getPublicBaseUrl();
            if (base != null && !base.isBlank()) return base.replaceAll("/+$", "") + "/" + key;
        }
        return presignedUrl(key);
    }

    @Override
    public String presignUploadPart(String key, String uploadId, int partNumber, Duration expiry) {
        Holder h = holder();
        ensureCors(h);
        UploadPartRequest part = UploadPartRequest.builder()
                .bucket(h.settings.getBucket()).key(key).uploadId(uploadId).partNumber(partNumber).build();
        return h.presigner.presignUploadPart(UploadPartPresignRequest.builder()
                .signatureDuration(expiry).uploadPartRequest(part).build()).url().toString();
    }

    @Override
    public String presignPutObject(String key, Duration expiry) {
        Holder h = holder();
        ensureCors(h);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(h.settings.getBucket()).key(key).build();
        return h.presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(expiry).putObjectRequest(request).build()).url().toString();
    }

    @Override
    public void testConnection() {
        Holder h = holder();
        try {
            h.client.headBucket(HeadBucketRequest.builder().bucket(h.settings.getBucket()).build());
        } catch (S3Exception e) {
            if (e.statusCode() == 404 && h.settings.isAutoCreateBucket()) {
                h.client.createBucket(CreateBucketRequest.builder().bucket(h.settings.getBucket()).build());
                log.info("bucket created: {}", h.settings.getBucket());
            } else {
                throw e;
            }
        }
        ensureCors(h);
    }

    /** 浏览器直传/直下需要桶级 CORS（放行 OPTIONS 预检并暴露 ETag），每个配置指纹只下发一次。 */
    private void ensureCors(Holder h) {
        if (h.fingerprint.equals(corsAppliedFor)) return;
        synchronized (this) {
            if (h.fingerprint.equals(corsAppliedFor)) return;
            try {
                h.client.putBucketCors(PutBucketCorsRequest.builder()
                        .bucket(h.settings.getBucket())
                        .corsConfiguration(CORSConfiguration.builder()
                                .corsRules(CORSRule.builder()
                                        .allowedOrigins("*")
                                        .allowedMethods("GET", "HEAD", "PUT", "POST", "DELETE")
                                        .allowedHeaders("*")
                                        .exposeHeaders("ETag", "x-amz-request-id")
                                        .maxAgeSeconds(3600)
                                        .build())
                                .build())
                        .build());
                corsAppliedFor = h.fingerprint;
                log.info("RustFS bucket CORS 已配置: bucket={}", h.settings.getBucket());
            } catch (RuntimeException e) {
                // RustFS 旧版本或权限不足时不应拖垮上传，仅告警；可改用环境变量放行跨域
                log.warn("配置 RustFS bucket CORS 失败（浏览器直传可能被跨域拦截）: bucket={} error={}",
                        h.settings.getBucket(), e.getMessage());
            }
        }
    }

    /** 预签名使用配置里的对外 RustFS 地址：publicBaseUrl 只取协议+主机+端口，留空则取 endpoint。 */
    private static String presignEndpoint(StorageSettings settings) {
        String base = settings.getPublicBaseUrl();
        if (base == null || base.isBlank()) return settings.getEndpoint();
        String trimmed = base.replaceAll("/+$", "");
        try {
            URI uri = URI.create(trimmed);
            if (uri.getScheme() != null && uri.getAuthority() != null) {
                return uri.getScheme() + "://" + uri.getAuthority();
            }
        } catch (IllegalArgumentException ignored) {
            // 非标准地址则原样作为端点使用
        }
        return trimmed;
    }

    private static final class Holder implements AutoCloseable {
        final String fingerprint;
        final StorageSettings settings;
        final S3Client client;
        final S3Presigner presigner;

        Holder(String fingerprint, StorageSettings s) {
            this.fingerprint = fingerprint;
            this.settings = s;
            StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(s.getAccessKey(), s.getSecretKey()));
            S3Configuration s3Configuration = S3Configuration.builder()
                    .pathStyleAccessEnabled(s.isPathStyleAccess()).build();
            this.client = S3Client.builder()
                    .endpointOverride(URI.create(s.getEndpoint()))
                    .region(Region.of(s.getRegion()))
                    .credentialsProvider(credentials)
                    .serviceConfiguration(s3Configuration)
                    .build();
            this.presigner = S3Presigner.builder()
                    .endpointOverride(URI.create(presignEndpoint(s)))
                    .region(Region.of(s.getRegion()))
                    .credentialsProvider(credentials)
                    .serviceConfiguration(s3Configuration)
                    .build();
        }

        @Override
        public void close() {
            try { client.close(); } catch (Exception ignored) { }
            try { presigner.close(); } catch (Exception ignored) { }
        }
    }
}
