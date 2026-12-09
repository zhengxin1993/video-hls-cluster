package com.bm.video.domain.model.job;

import java.time.Instant;

/**
 * 单个清晰度的切片任务。
 *
 * <p>(job_id, rendition_id) 在存储层有唯一约束，这是「同一个视频不重复切片」的最终防线；
 * 即使两个节点同时收到同一任务，也只有一个能插入成功。</p>
 */
public final class SliceTask {

    public enum Status { PENDING, RUNNING, COMPLETED, FAILED }

    private final String jobId;
    private final String renditionId;
    private final String objectPrefix;
    private Status status = Status.PENDING;
    private int segmentCount;
    private String errorMessage;
    private Instant updatedAt = Instant.now();

    public SliceTask(String jobId, String renditionId, String objectPrefix) {
        this.jobId = jobId;
        this.renditionId = renditionId;
        this.objectPrefix = objectPrefix;
    }

    public void markRunning() { this.status = Status.RUNNING; touch(); }
    public void markCompleted(int segmentCount) {
        this.status = Status.COMPLETED;
        this.segmentCount = segmentCount;
        this.errorMessage = null;
        touch();
    }
    public void markFailed(String message) {
        this.status = Status.FAILED;
        this.errorMessage = message;
        touch();
    }
    public boolean isCompleted() { return status == Status.COMPLETED; }
    public boolean isFailed() { return status == Status.FAILED; }

    private void touch() { this.updatedAt = Instant.now(); }

    public String jobId() { return jobId; }
    public String renditionId() { return renditionId; }
    public String objectPrefix() { return objectPrefix; }
    public Status status() { return status; }
    public int segmentCount() { return segmentCount; }
    public String errorMessage() { return errorMessage; }
    public Instant updatedAt() { return updatedAt; }

    public static SliceTask restore(String jobId, String renditionId, String objectPrefix,
                                    String status, int segmentCount, String errorMessage, Instant updatedAt) {
        SliceTask task = new SliceTask(jobId, renditionId, objectPrefix);
        task.status = Status.valueOf(status);
        task.segmentCount = segmentCount;
        task.errorMessage = errorMessage;
        if (updatedAt != null) task.updatedAt = updatedAt;
        return task;
    }
}
