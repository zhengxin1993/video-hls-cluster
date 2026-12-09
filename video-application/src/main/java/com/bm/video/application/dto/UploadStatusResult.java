package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** 上传会话状态查询结果。 */
@Schema(description = "上传会话当前状态与已完成分片列表")
public record UploadStatusResult(
        @Schema(description = "上传会话 ID") String uploadId,
        @Schema(description = "会话状态：INITIATED / UPLOADING / COMPLETED / FAILED / ABORTED",
                example = "UPLOADING") String status,
        @Schema(description = "文件总大小（字节）") long fileSize,
        @Schema(description = "总分片数") int totalChunks,
        @Schema(description = "已成功写入对象存储的分片序号") List<Integer> uploadedChunks,
        @Schema(description = "关联的 assetId；自定义时未完成也会返回，自动生成时完成后才有") String assetId,
        @Schema(description = "会话创建时间（ISO-8601）") Instant createdAt) {
}
