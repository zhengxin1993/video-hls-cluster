package com.bm.video.domain.repository;

import com.bm.video.domain.model.job.NodeJobAssignment;

import java.util.List;

/** 跨节点可见的活动任务租约：任务开始时登记，结束时释放，供负载视图与分片策略共用。 */
public interface NodeJobAssignmentRepository {

    void assign(String jobId, String nodeId, String assetId);

    void release(String jobId);

    List<NodeJobAssignment> active();

    int activeJobsByNode(String nodeId);
}
