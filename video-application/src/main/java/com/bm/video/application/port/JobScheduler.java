package com.bm.video.application.port;

import com.bm.video.domain.model.job.TranscodeJob;

import java.time.Duration;
import java.util.concurrent.CompletionStage;

/** 把任务投递给 Pekko Cluster Sharding 中唯一负责该 jobId 的实体。 */
public interface JobScheduler {

    /** 同步接口：等待执行结果。 */
    CompletionStage<JobExecutionResult> submitAndWait(TranscodeJob job, Duration timeout);

    /** 异步接口：投递后立即返回，结果通过回调通知。 */
    void submitAsync(TranscodeJob job);
}
