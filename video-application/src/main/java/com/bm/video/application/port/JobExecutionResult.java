package com.bm.video.application.port;

import com.bm.video.domain.model.job.OutputArtifact;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 同步接口与回调共用的结果结构：成功标记 + 各清晰度 m3u8 下载地址列表。 */
@Schema(description = "导入结果：成功标记 + 各清晰度 m3u8 下载地址列表（同步返回与异步回调同结构）")
public record JobExecutionResult(
        @Schema(description = "任务 ID") String jobId,
        @Schema(description = "是否切片成功", example = "true") boolean success,
        @Schema(description = "结果说明；失败时为错误原因", example = "ok") String message,
        @Schema(description = "输出产物列表；失败时为空数组") List<OutputArtifact> outputs) {

    public static JobExecutionResult ok(String jobId, List<OutputArtifact> outputs) {
        return new JobExecutionResult(jobId, true, "ok", outputs);
    }

    public static JobExecutionResult failure(String jobId, String message) {
        return new JobExecutionResult(jobId, false, message, List.of());
    }
}
