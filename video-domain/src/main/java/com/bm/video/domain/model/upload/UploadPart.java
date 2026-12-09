package com.bm.video.domain.model.upload;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 已成功写入对象存储的上传分片。
 *
 * @param index     从 0 开始的分片序号
 * @param etag      对象存储返回的 ETag，完成 multipart upload 时必须原样回传
 * @param size      分片字节数
 * @param checksum  客户端提供的分片校验值，用于幂等判定
 * @param uploadedAt 上传时间
 */
@Schema(description = "已成功写入对象存储的上传分片（用于断点续传对齐进度）")
public record UploadPart(
        @Schema(description = "分片序号（从 0 开始）", example = "0") int index,
        @Schema(description = "对象存储返回的 ETag，合并时必须原样回传") String etag,
        @Schema(description = "分片字节数", example = "8388608") long size,
        @Schema(description = "客户端分片校验值，用于重复提交幂等判定") String checksum,
        @Schema(description = "上传完成时间（ISO-8601）") Instant uploadedAt) {
    public UploadPart {
        if (index < 0) {
            throw new IllegalArgumentException("chunk index must be >= 0");
        }
    }
}
