package com.bm.video.application.port.cluster;

import io.swagger.v3.oas.annotations.media.Schema;

/** 单个节点的实时处理负载。 */
@Schema(description = "集群节点的实时负载：正在处理的任务数、视频数与繁忙状态")
public record NodeWorkloadView(
        @Schema(description = "节点标识，remoting host:port", example = "127.0.0.1:25520") String nodeId,
        @Schema(description = "正在处理的任务数") int activeJobs,
        @Schema(description = "正在处理的不同视频数") int activeVideos,
        @Schema(description = "配置的每节点并发上限") int capacity,
        @Schema(description = "负载百分比（activeJobs / capacity）") int loadPercent,
        @Schema(description = "状态：BUSY / IDLE / OFFLINE", example = "BUSY") String status,
        @Schema(description = "是否当前查询所在节点") boolean self,
        @Schema(description = "是否仍在 Pekko 集群成员列表中") boolean member) {
}
