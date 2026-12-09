package com.bm.video.infrastructure.actor.protocol;

import com.bm.video.application.port.JobExecutionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import org.apache.pekko.actor.typed.ActorRef;

/** 启动/重新投递任务；replyTo 为空表示异步 fire-and-forget。 */
@Schema(description = "启动或重新投递切片任务；异步场景下 replyTo 可为空")
public record StartJob(
        @Schema(description = "任务 ID，同时作为 Cluster Sharding 的 entityId") String jobId,
        @Schema(description = "结果回复邮箱；同步接口用它等待执行结果") ActorRef<JobExecutionResult> replyTo) implements Command {
}
