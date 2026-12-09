package com.bm.video.infrastructure.actor;

import com.bm.video.application.port.JobExecutionResult;
import com.bm.video.application.service.JobExecutionService;
import org.apache.pekko.actor.typed.Behavior;
import org.apache.pekko.actor.typed.javadsl.ActorContext;
import org.apache.pekko.actor.typed.javadsl.Behaviors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

import com.bm.video.infrastructure.actor.protocol.*;

/**
 * 集群分片实体：同一个 jobId 在集群内至多一个实例，因此不会重复切片。
 * 阻塞的 ffmpeg / S3 IO 提交到独立线程池，完成后 pipeToSelf 回投，mailbox 永不阻塞。
 */
public final class VideoJobActor {

    private static final Logger log = LoggerFactory.getLogger(VideoJobActor.class);

    private final ActorContext<Command> ctx;
    private final String jobId;
    private final JobExecutionService executionService;
    private final Executor executor;

    private VideoJobActor(ActorContext<Command> ctx, String jobId,
                          JobExecutionService executionService, Executor executor) {
        this.ctx = ctx;
        this.jobId = jobId;
        this.executionService = executionService;
        this.executor = executor;
    }

    public static Behavior<Command> create(String jobId, JobExecutionService service, Executor executor) {
        return Behaviors.setup(ctx -> new VideoJobActor(ctx, jobId, service, executor).behavior());
    }

    private Behavior<Command> behavior() {
        return Behaviors.<Command>receive(Command.class)
                .onMessage(StartJob.class, this::onStart)
                .onMessage(ExecutionCompleted.class, this::onCompleted)
                .build();
    }

    private Behavior<Command> onStart(StartJob msg) {
        String id = msg.jobId() == null ? jobId : msg.jobId();
        log.debug("job {} started on {}", id, ctx.getSelf().path());
        CompletionStage<JobExecutionResult> stage = CompletableFuture.supplyAsync(
                () -> executionService.execute(id), executor);
        ctx.pipeToSelf(stage, (result, error) -> new ExecutionCompleted(
                result != null ? result : JobExecutionResult.failure(id, String.valueOf(error)),
                msg.replyTo()));
        return Behaviors.same();
    }

    private Behavior<Command> onCompleted(ExecutionCompleted msg) {
        if (msg.replyTo() != null) {
            msg.replyTo().tell(msg.result());
        }
        return Behaviors.same();
    }
}
