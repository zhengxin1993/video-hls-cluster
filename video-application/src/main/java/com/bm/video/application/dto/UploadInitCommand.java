package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 初始化/恢复上传会话命令。 */
@Schema(description = "初始化断点续传会话；fileHash + fileSize 命中未完成会话时自动恢复")
public record UploadInitCommand(
        @Schema(description = "原始文件名", example = "demo.mp4") String fileName,
        @Schema(description = "文件总字节数", example = "12345678") long fileSize,
        @Schema(description = "MIME 类型", example = "video/mp4") String contentType,
        @Schema(description = "SHA-256 文件摘要，用于秒传与续传", example = "9f86d081...") String fileHash,
        @Schema(description = "期望分片大小(MB)，留空使用配置默认值", example = "8") Integer chunkSizeMb,
        @Schema(description = "自定义 assetId，同时作为后续 jobId；留空则自动生成",
                example = "demo-video-001") String assetId) {
}
