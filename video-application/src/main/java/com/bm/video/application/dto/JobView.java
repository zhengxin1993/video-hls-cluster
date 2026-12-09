package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 任务列表/详情只读视图。 */
@Schema(description = "转码任务只读视图：状态、档位与产物数量")
public record JobView(
        @Schema(description = "任务 ID") String jobId,
        @Schema(description = "视频资产 ID") String assetId,
        @Schema(description = "任务状态：PENDING/RUNNING/SUCCEEDED/FAILED/CANCELLED", example = "SUCCEEDED") String status,
        @Schema(description = "状态说明或失败原因") String message,
        @Schema(description = "请求的清晰度档位数") int renditionCount,
        @Schema(description = "已产出的 m3u8 数量") int outputCount,
        @Schema(description = "源视频的临时预签名查看地址（有效期同 storage.presignExpirySeconds）") String sourceUrl,
        @Schema(description = "创建时间（ISO-8601）") Instant createdAt,
        @Schema(description = "最后更新时间（ISO-8601）") Instant updatedAt) {
}
