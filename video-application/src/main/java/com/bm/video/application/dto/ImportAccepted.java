package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 异步导入受理结果。 */
@Schema(description = "异步导入已受理：调用方凭 jobId 查状态或等待回调")
public record ImportAccepted(
        @Schema(description = "任务 ID") String jobId,
        @Schema(description = "任务状态", example = "PENDING") String status,
        @Schema(description = "受理说明", example = "任务已提交，完成后回调") String message) {
}
