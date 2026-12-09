package com.bm.video.application.port;

import io.swagger.v3.oas.annotations.media.Schema;

/** 对象存储分片回执。 */
@Schema(description = "对象存储 Multipart Upload 的分片回执")
public record StoredPart(
        @Schema(description = "分片编号（S3 从 1 开始）", example = "1") int partNumber,
        @Schema(description = "对象存储返回的 ETag") String etag,
        @Schema(description = "分片字节数", example = "8388608") long size) {
}
