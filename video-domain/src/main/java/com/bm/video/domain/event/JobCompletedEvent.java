package com.bm.video.domain.event;

import com.bm.video.domain.model.job.OutputArtifact;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 任务成功领域事件，异步回调由应用层监听并分发。 */
@Schema(description = "任务成功事件；异步场景会 POST 到 callbackUrl，字段与同步返回一致")
public record JobCompletedEvent(
        @Schema(description = "任务 ID") String jobId,
        @Schema(description = "视频资产 ID") String assetId,
        @Schema(description = "成功标记，固定为 true") boolean success,
        @Schema(description = "结果说明", example = "ok") String message,
        @Schema(description = "各清晰度 m3u8 下载地址列表") List<OutputArtifact> outputs,
        @Schema(description = "回调地址") String callbackUrl,
        @Schema(description = "回调签名密钥") String callbackSecret) {
}
