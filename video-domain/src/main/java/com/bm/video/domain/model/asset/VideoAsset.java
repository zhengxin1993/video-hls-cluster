package com.bm.video.domain.model.asset;

import com.bm.video.domain.service.BusinessId;

import java.time.Instant;

/** 已完整上传到对象存储的源视频资产。 */
public final class VideoAsset {

    private final String assetId;
    private final String uploadId;
    private final String objectKey;
    private final String fileName;
    private final long size;
    private final String contentType;
    private final String checksum;
    private final Instant createdAt;

    public VideoAsset(String assetId, String uploadId, String objectKey, String fileName,
                      long size, String contentType, String checksum, Instant createdAt) {
        this.assetId = BusinessId.requireValid(assetId, "assetId");
        this.uploadId = uploadId;
        this.objectKey = objectKey;
        this.fileName = fileName;
        this.size = size;
        this.contentType = contentType;
        this.checksum = checksum;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
    }

    public String assetId() { return assetId; }
    public String uploadId() { return uploadId; }
    public String objectKey() { return objectKey; }
    public String fileName() { return fileName; }
    public long size() { return size; }
    public String contentType() { return contentType; }
    public String checksum() { return checksum; }
    public Instant createdAt() { return createdAt; }
}
