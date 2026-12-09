package com.bm.video.domain.model.upload;

import com.bm.video.domain.service.BusinessId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 断点续传聚合根。
 *
 * <p>一个会话对应一次 S3 Multipart Upload。分片序号与 ETag 落库，
 * 因此进程重启或客户端重连后可以只传缺失分片；相同序号 + 相同 checksum 重复提交直接返回已存 ETag。</p>
 */
public final class UploadSession {

    private final String uploadId;
    private final String fileName;
    private final long fileSize;
    private final String contentType;
    private final String fileHash;
    private final int chunkSize;
    private final int totalChunks;
    private final Map<Integer, UploadPart> parts = new LinkedHashMap<>();
    private final Instant createdAt;

    private UploadStatus status = UploadStatus.INITIATED;
    private String storageUploadId;
    private String assetId;
    private Instant updatedAt;

    public UploadSession(String uploadId, String fileName, long fileSize, String contentType,
                         String fileHash, int chunkSize, Instant createdAt) {
        if (uploadId == null || uploadId.isBlank()) {
            throw new IllegalArgumentException("uploadId is required");
        }
        if (fileSize <= 0) {
            throw new IllegalArgumentException("fileSize must be positive");
        }
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive");
        }
        this.uploadId = uploadId;
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.contentType = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        this.fileHash = fileHash;
        this.chunkSize = chunkSize;
        this.totalChunks = (int) Math.ceil((double) fileSize / chunkSize);
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.updatedAt = this.createdAt;
    }

    public void attachStorageUpload(String storageUploadId) {
        this.storageUploadId = storageUploadId;
        this.status = UploadStatus.UPLOADING;
        touch();
    }

    /** 小分片暂存模式没有 S3 multipart id，只标记会话进入上传中。 */
    public void markUploading() {
        this.status = UploadStatus.UPLOADING;
        touch();
    }

    /**
     * 记录一个已上传分片。相同序号且 checksum 一致时幂等返回原分片，不产生重复 part。
     */
    public UploadPart recordPart(int index, String etag, long size, String checksum) {
        if (index < 0 || index >= totalChunks) {
            throw new IllegalArgumentException("chunk index out of range: " + index);
        }
        UploadPart existing = parts.get(index);
        if (existing != null && existing.checksum() != null && existing.checksum().equals(checksum)) {
            return existing;
        }
        UploadPart part = new UploadPart(index, etag, size, checksum, Instant.now());
        parts.put(index, part);
        touch();
        return part;
    }

    /** 显式移除某个分片（对象存储侧已删除或校验失败时调用）。 */
    public void discardPart(int index) {
        parts.remove(index);
        touch();
    }

    public void replaceParts(Map<Integer, UploadPart> fromStorage) {
        parts.clear();
        if (fromStorage != null) {
            parts.putAll(fromStorage);
        }
        touch();
    }

    public List<Integer> missingChunks() {
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < totalChunks; i++) {
            if (!parts.containsKey(i)) {
                missing.add(i);
            }
        }
        return missing;
    }

    public boolean isComplete() {
        return parts.size() == totalChunks;
    }

    /** 上传完成前预置业务 ID；后续 import 直接使用它作为 jobId。 */
    public void assignAssetId(String assetId) {
        if (status == UploadStatus.COMPLETED || status == UploadStatus.ABORTED) {
            throw new IllegalStateException("上传会话已结束，不能修改 assetId");
        }
        String valid = BusinessId.requireValid(assetId, "assetId");
        if (this.assetId != null && !this.assetId.equals(valid)) {
            throw new IllegalArgumentException("assetId 与当前上传会话不一致: " + this.assetId);
        }
        this.assetId = valid;
        touch();
    }

    /** 仅供仓储从数据库还原：自定义 assetId 在未完成会话里也会存在，不应触发完成校验。 */
    public void restoreAssetId(String assetId) {
        if (assetId != null && !assetId.isBlank()) {
            this.assetId = BusinessId.requireValid(assetId, "assetId");
        }
    }

    /** 仅供仓储从数据库还原已完成的会话。 */
    public void restoreCompleted(String assetId) {
        restoreAssetId(assetId);
        this.status = UploadStatus.COMPLETED;
    }

    public void markCompleted(String assetId) {
        if (!isComplete()) {
            throw new IllegalStateException("cannot complete upload with missing chunks: " + missingChunks());
        }
        String valid = BusinessId.requireValid(assetId, "assetId");
        if (this.assetId != null && !this.assetId.equals(valid)) {
            throw new IllegalArgumentException("assetId 与当前上传会话不一致: " + this.assetId);
        }
        this.assetId = valid;
        this.status = UploadStatus.COMPLETED;
        touch();
    }

    public void markAborted() {
        this.status = UploadStatus.ABORTED;
        touch();
    }

    public void markFailed() {
        this.status = UploadStatus.FAILED;
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public String uploadId() { return uploadId; }
    public String fileName() { return fileName; }
    public long fileSize() { return fileSize; }
    public String contentType() { return contentType; }
    public String fileHash() { return fileHash; }
    public int chunkSize() { return chunkSize; }
    public int totalChunks() { return totalChunks; }
    public Map<Integer, UploadPart> parts() { return Map.copyOf(parts); }
    public UploadStatus status() { return status; }
    public String storageUploadId() { return storageUploadId; }
    public String assetId() { return assetId; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
