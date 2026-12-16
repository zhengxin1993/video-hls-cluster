package com.bm.video.app.config;

import com.bm.video.domain.model.config.DownloadMode;
import com.bm.video.domain.model.config.StorageSettings;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.yml 中的 S3/RustFS 启动期配置；启动时覆盖 app_config 里的存储段。 */
@ConfigurationProperties(prefix = "app.storage")
public final class StorageProperties {

    private String endpoint = "http://127.0.0.1:9000";
    private String region = "us-east-1";
    private String bucket = "video-hls";
    private String accessKey = "rustfs";
    private String secretKey = "rustfs12345";
    private boolean pathStyleAccess = true;
    private String publicBaseUrl = "";
    private DownloadMode downloadMode = DownloadMode.PROXY;
    private int presignExpirySeconds = 3600;
    private boolean autoCreateBucket = true;

    public StorageSettings toStorageSettings() {
        StorageSettings settings = new StorageSettings();
        settings.setEndpoint(endpoint);
        settings.setRegion(region);
        settings.setBucket(bucket);
        settings.setAccessKey(accessKey);
        settings.setSecretKey(secretKey);
        settings.setPathStyleAccess(pathStyleAccess);
        settings.setPublicBaseUrl(publicBaseUrl);
        settings.setDownloadMode(downloadMode == null ? DownloadMode.PROXY : downloadMode);
        settings.setPresignExpirySeconds(presignExpirySeconds);
        settings.setAutoCreateBucket(autoCreateBucket);
        return settings;
    }

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getBucket() { return bucket; }
    public void setBucket(String bucket) { this.bucket = bucket; }
    public String getAccessKey() { return accessKey; }
    public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
    public String getSecretKey() { return secretKey; }
    public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
    public boolean isPathStyleAccess() { return pathStyleAccess; }
    public void setPathStyleAccess(boolean pathStyleAccess) { this.pathStyleAccess = pathStyleAccess; }
    public String getPublicBaseUrl() { return publicBaseUrl; }
    public void setPublicBaseUrl(String publicBaseUrl) { this.publicBaseUrl = publicBaseUrl; }
    public DownloadMode getDownloadMode() { return downloadMode; }
    public void setDownloadMode(DownloadMode downloadMode) { this.downloadMode = downloadMode; }
    public int getPresignExpirySeconds() { return presignExpirySeconds; }
    public void setPresignExpirySeconds(int presignExpirySeconds) { this.presignExpirySeconds = presignExpirySeconds; }
    public boolean isAutoCreateBucket() { return autoCreateBucket; }
    public void setAutoCreateBucket(boolean autoCreateBucket) { this.autoCreateBucket = autoCreateBucket; }
}
