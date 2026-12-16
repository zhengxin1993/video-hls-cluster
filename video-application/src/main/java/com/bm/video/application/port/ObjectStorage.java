package com.bm.video.application.port;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** 对象存储端口，由 RustFS/S3 适配器实现；领域与应用层不感知 AWS SDK。 */
public interface ObjectStorage {

    String createMultipartUpload(String key, String contentType);

    List<StoredPart> listParts(String key, String uploadId);

    StoredPart uploadPart(String key, String uploadId, int partNumber, byte[] data);

    void completeMultipartUpload(String key, String uploadId, List<StoredPart> parts);

    void abortMultipartUpload(String key, String uploadId);

    void putObject(String key, Path file, String contentType);

    void putObject(String key, byte[] bytes, String contentType);

    InputStream getObject(String key);

    void downloadToFile(String key, Path target);

    boolean exists(String key);

    void deleteObject(String key);

    /** 对外可下载地址（预签名或 public baseUrl 拼接）。 */
    String downloadUrl(String key);

    /** 强制预签名直连地址（配置地址 + 临时 token），忽略 publicBaseUrl。 */
    String presignedUrl(String key);

    /** 按下载模式返回对外地址：PUBLIC 用公开直链，其余用预签名。 */
    String playbackUrl(String key);

    /**
     * 预签名分片上传地址：前端拿到后直接 PUT 到 RustFS，不经后端中转。
     * @param key       目标对象键
     * @param uploadId  multipart upload id
     * @param partNumber 分片编号（从 1 开始）
     * @param expiry    签名有效期
     */
    String presignUploadPart(String key, String uploadId, int partNumber, Duration expiry);

    /** 预签名整体 PUT 地址，用于小分片暂存对象这类单对象直传。 */
    String presignPutObject(String key, Duration expiry);

    void testConnection();
}
