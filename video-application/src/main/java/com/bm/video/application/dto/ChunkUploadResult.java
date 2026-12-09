package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 单个分片上传回执。 */
@Schema(description = "单个分片上传结果；reused=true 表示命中相同 index+checksum，直接返回原 ETag")
public record ChunkUploadResult(
        @Schema(description = "分片序号（从 0 开始）", example = "0") int index,
        @Schema(description = "对象存储返回的 ETag，合并分片时必须原样回传") String etag,
        @Schema(description = "是否复用已上传分片，未产生新的存储写入") boolean reused) {
}
