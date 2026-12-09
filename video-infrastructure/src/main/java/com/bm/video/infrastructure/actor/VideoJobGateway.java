package com.bm.video.infrastructure.actor;

import com.bm.video.application.port.JobExecutionResult;
import com.bm.video.application.port.JobScheduler;
import com.bm.video.application.service.JobExecutionService;
import com.bm.video.domain.model.job.TranscodeJob;
import org.apache.pekko.actor.typed.ActorSystem;
import org.apache.pekko.actor.typed.javadsl.AskPattern;
import org.apache.pekko.cluster.sharding.typed.javadsl.ClusterSharding;
import org.apache.pekko.cluster.sharding.typed.javadsl.Entity;
import org.apache.pekko.cluster.sharding.typed.javadsl.EntityRef;
import org.apache.pekko.cluster.sharding.typed.javadsl.EntityTypeKey;
import org.apache.pekko.cluster.sharding.ShardCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

import com.bm.video.infrastructure.actor.protocol.Command;
import com.bm.video.infrastructure.actor.protocol.StartJob;

/** 应用门面：把任务映射到 Cluster Sharding 的 entityRefFor(jobId)。 */
public final class VideoJobGateway implements JobScheduler {

    private static final Logger log = LoggerFactory.getLogger(VideoJobGateway.class);

    private final ActorSystem<?> system;
    private final ClusterSharding sharding;
    private final EntityTypeKey<Command> typeKey = EntityTypeKey.create(Command.class, "video-job");
    private final Duration defaultAskTimeout;

    public VideoJobGateway(ActorSystem<?> system, JobExecutionService executionService,
                           Executor workerExecutor, Duration defaultAskTimeout,
                           ShardCoordinator.ShardAllocationStrategy allocationStrategy) {
        this.system = system;
        this.defaultAskTimeout = defaultAskTimeout;
        this.sharding = ClusterSharding.get(system);
        this.sharding.init(Entity.of(typeKey, ctx ->
                        VideoJobActor.create(ctx.getEntityId(), executionService, workerExecutor))
                .withAllocationStrategy(allocationStrategy));
        log.info("cluster sharding initialized: typeKey={}, strategy={}", typeKey.name(),
                allocationStrategy.getClass().getSimpleName());
    }

    @Override
    public CompletionStage<JobExecutionResult> submitAndWait(TranscodeJob job, Duration timeout) {
        Duration actual = timeout == null || timeout.isZero() ? defaultAskTimeout : timeout;
        return AskPattern.ask(ref(job.jobId()),
                replyTo -> new StartJob(job.jobId(), replyTo), actual, system.scheduler());
    }

    @Override
    public void submitAsync(TranscodeJob job) {
        ref(job.jobId()).tell(new StartJob(job.jobId(), null));
    }

    private EntityRef<Command> ref(String jobId) {
        return sharding.entityRefFor(typeKey, jobId);
    }
}
