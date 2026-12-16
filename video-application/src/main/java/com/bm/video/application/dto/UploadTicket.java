package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 单个分片的预签名上传凭证，前端据此把该分片直传到 RustFS。 */
@Schema(description = "分片预签名上传凭证：前端用 PUT + url 直传对象存储，不经后端中转")
public record UploadTicket(
        @Schema(description = "分片序号（从 0 开始），与 init 返回的 uploadedChunks 对应", example = "0") int index,
        @Schema(description = "带临时签名的上传地址（含 X-Amz 临时 token）",
                example = "http://127.0.0.1:9000/video-hls/sources/...?X-Amz-Algorithm=...") String url) {
}
