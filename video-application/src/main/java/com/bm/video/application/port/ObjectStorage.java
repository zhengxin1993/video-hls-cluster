package com.bm.video.application.port;

import java.io.InputStream;
import java.nio.file.Path;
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

    void testConnection();
}
