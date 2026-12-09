package com.bm.video.domain.model.job;

import java.time.Instant;

/** 一条「某节点正在处理某视频」的租约记录，任务结束后立即释放。 */
public record NodeJobAssignment(
        String jobId,
        String nodeId,
        String assetId,
        Instant startedAt) {
}
