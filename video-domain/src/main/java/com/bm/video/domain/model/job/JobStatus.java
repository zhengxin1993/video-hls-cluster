package com.bm.video.domain.model.job;

/** 转码切片任务状态。 */
public enum JobStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED
}
