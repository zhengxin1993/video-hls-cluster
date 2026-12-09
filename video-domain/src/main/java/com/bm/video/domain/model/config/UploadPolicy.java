package com.bm.video.domain.model.config;

import java.util.ArrayList;
import java.util.List;

/** 前端断点续传策略。 */
public final class UploadPolicy {

    private int chunkSizeMb = 8;
    private int maxFileSizeMb = 20 * 1024;
    private int maxChunksPerUpload = 10000;
    private List<String> allowedExtensions = new ArrayList<>(List.of(
            "mp4", "mov", "mkv", "avi", "webm", "flv", "m4v", "ts", "mpg", "wmv"));
    private int sessionTtlHours = 48;
    private boolean requireFileHash = false;

    public int getChunkSizeMb() { return chunkSizeMb; }
    public void setChunkSizeMb(int chunkSizeMb) { this.chunkSizeMb = chunkSizeMb; }
    public int getMaxFileSizeMb() { return maxFileSizeMb; }
    public void setMaxFileSizeMb(int maxFileSizeMb) { this.maxFileSizeMb = maxFileSizeMb; }
    public int getMaxChunksPerUpload() { return maxChunksPerUpload; }
    public void setMaxChunksPerUpload(int maxChunksPerUpload) { this.maxChunksPerUpload = maxChunksPerUpload; }
    public List<String> getAllowedExtensions() { return allowedExtensions; }
    public void setAllowedExtensions(List<String> allowedExtensions) {
        this.allowedExtensions = allowedExtensions == null ? new ArrayList<>() : new ArrayList<>(allowedExtensions);
    }
    public int getSessionTtlHours() { return sessionTtlHours; }
    public void setSessionTtlHours(int sessionTtlHours) { this.sessionTtlHours = sessionTtlHours; }
    public boolean isRequireFileHash() { return requireFileHash; }
    public void setRequireFileHash(boolean requireFileHash) { this.requireFileHash = requireFileHash; }

    public void validate() {
        if (chunkSizeMb < 1 || chunkSizeMb > 128) throw new IllegalArgumentException("chunkSizeMb 需在 1 ~ 128 之间");
        if (maxFileSizeMb < 1) throw new IllegalArgumentException("maxFileSizeMb 必须大于 0");
        if (sessionTtlHours < 1 || sessionTtlHours > 24 * 30) {
            throw new IllegalArgumentException("sessionTtlHours 需在 1 ~ 720 之间");
        }
    }
}
