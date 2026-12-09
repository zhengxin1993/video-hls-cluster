package com.bm.video.application.port.cluster;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 集群信息只读视图。 */
@Schema(description = "Pekko 集群概况：成员列表、分片数、当前节点入群状态")
public record ClusterView(
        @Schema(description = "ActorSystem 名称", example = "video-hls-system") String actorSystem,
        @Schema(description = "当前节点 remoting 地址", example = "pekko://video-hls-system@127.0.0.1:25520") String selfAddress,
        @Schema(description = "注册中心 provider", example = "nacos") String provider,
        @Schema(description = "注册服务名", example = "video-hls-cluster") String serviceName,
        @Schema(description = "Cluster Sharding 分片数", example = "32") int shardCount,
        @Schema(description = "集群成员地址列表") List<String> members,
        @Schema(description = "当前节点是否已加入集群") boolean clusterJoined) {
}
