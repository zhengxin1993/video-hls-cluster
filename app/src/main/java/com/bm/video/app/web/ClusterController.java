package com.bm.video.app.web;

import com.bm.video.application.port.ClusterQuery;
import com.bm.video.application.port.cluster.ClusterView;
import com.bm.video.application.port.cluster.ClusterWorkloadView;
import com.bm.video.application.port.cluster.PeerView;
import com.bm.video.application.port.cluster.PlacementView;
import com.bm.video.app.config.PekkoProperties;
import com.bm.video.application.service.ConfigApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

@RestController
@RequestMapping("/api/cluster")
@Tag(name = "Cluster", description = "Pekko 集群、服务发现与分布预览")
public class ClusterController {

    private final ClusterQuery cluster;
    private final PekkoProperties properties;
    private final ConfigApplicationService configService;

    private final ThreadPoolExecutor jobWorkerExecutor;

    public ClusterController(ClusterQuery cluster, PekkoProperties properties,
                             ConfigApplicationService configService, ThreadPoolExecutor jobWorkerExecutor) {
        this.cluster = cluster;
        this.properties = properties;
        this.configService = configService;
        this.jobWorkerExecutor = jobWorkerExecutor;
    }

    @GetMapping("/info")
    @Operation(summary = "集群信息", description = "成员列表、分片数、当前节点是否已入群")
    public ClusterView info() {
        return cluster.info();
    }

    @GetMapping("/peers")
    @Operation(summary = "从注册中心发现的实例列表", description = "provider 由 yml 决定：config/zookeeper/consul/nacos")
    public List<PeerView> peers() {
        return cluster.peers();
    }

    @GetMapping("/placement")
    @Operation(summary = "视频分布预览", description = "按一致性哈希给出 videoId 归属节点与 1000 个样例 key 的分布统计")
    public PlacementView placement(
            @RequestParam(defaultValue = "demo-video-001") String videoId,
            @RequestParam(defaultValue = "160") int virtualNodes) {
        return cluster.placement(videoId, virtualNodes);
    }

    @GetMapping("/workload")
    @Operation(summary = "实时处理负载", description = "当前处理任务数、视频数，以及每个节点的繁忙/空闲状态")
    public ClusterWorkloadView workload() {
        return cluster.workload();
    }

    @GetMapping("/discovery")
    @Operation(summary = "当前生效的注册中心配置")
    public Map<String, Object> discovery() {
        PekkoProperties.Discovery d = properties.getDiscovery();
        return Map.of(
                "provider", d.getProvider().name(),
                "serviceName", d.getServiceName(),
                "lookupTimeout", d.getLookupTimeout().toString(),
                "actorSystemName", properties.getActorSystemName(),
                "remoting", properties.getRemotingHost() + ":" + properties.getRemotingPort(),
                "advertise", properties.getAdvertiseHost() + ":" + properties.getAdvertisePort(),
                "workerParallelism", configService.current().getCluster().getWorkerParallelism(),
                "workerPoolSize", jobWorkerExecutor.getCorePoolSize(),
                "workerParallelismYml", properties.getWorkerParallelism());
    }
}
