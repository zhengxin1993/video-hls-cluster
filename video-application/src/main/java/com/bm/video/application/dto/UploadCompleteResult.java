package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 上传完成结果。 */
@Schema(description = "分片合并完成的结果，assetId 用于后续视频导入")
public record UploadCompleteResult(
        @Schema(description = "视频资产 ID", example = "8b6f5d5e-1a2b-4c3d-9e8f-1234567890ab") String assetId,
        @Schema(description = "对象存储中的源文件键", example = "raw/8b6f5d5e/source.mp4") String objectKey,
        @Schema(description = "文件总大小（字节）", example = "12345678") long size) {
}
