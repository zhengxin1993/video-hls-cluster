package com.bm.video.infrastructure.actor.protocol;

import com.bm.video.application.port.JobExecutionResult;
import io.swagger.v3.oas.annotations.media.Schema;
import org.apache.pekko.actor.typed.ActorRef;

/** 实体执行完成消息。 */
@Schema(description = "任务实体执行完成消息，携带成功标记与 m3u8 下载地址列表")
public record ExecutionCompleted(
        @Schema(description = "执行结果：成功标记 + 各清晰度产物") JobExecutionResult result,
        @Schema(description = "结果回复邮箱") ActorRef<JobExecutionResult> replyTo) implements Command {
}
