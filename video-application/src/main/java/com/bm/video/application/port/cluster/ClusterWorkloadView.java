package com.bm.video.application.port.cluster;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 集群整体负载视图：当前处理任务数 + 每个节点的处理状态。 */
@Schema(description = "集群实时处理负载概览")
public record ClusterWorkloadView(
        @Schema(description = "集群当前正在处理的任务总数") int totalActiveJobs,
        @Schema(description = "集群当前正在处理的不同视频总数") int totalActiveVideos,
        @Schema(description = "繁忙节点数") int busyNodes,
        @Schema(description = "空闲节点数") int idleNodes,
        @Schema(description = "当前生效的分片策略", example = "weighted_average") String strategy,
        @Schema(description = "每节点任务并发上限") int capacityPerNode,
        @Schema(description = "各节点负载明细") List<NodeWorkloadView> nodes) {
}
