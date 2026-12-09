package com.bm.video.domain.event;

import io.swagger.v3.oas.annotations.media.Schema;

/** 任务失败领域事件；异步场景同样需要回调，调用方据此结束等待。 */
@Schema(description = "任务失败事件；success=false，调用方可据此结束等待")
public record JobFailedEvent(
        @Schema(description = "任务 ID") String jobId,
        @Schema(description = "视频资产 ID") String assetId,
        @Schema(description = "失败原因") String message,
        @Schema(description = "回调地址") String callbackUrl,
        @Schema(description = "回调签名密钥") String callbackSecret) {
}
