package com.bm.video.application.port;

import com.bm.video.application.port.cluster.ClusterView;
import com.bm.video.application.port.cluster.ClusterWorkloadView;
import com.bm.video.application.port.cluster.PeerView;
import com.bm.video.application.port.cluster.PlacementView;

import java.util.List;

/** 集群可观测性端口，由基础设施层实现；只读视图为独立 record，见 port.cluster 包。 */
public interface ClusterQuery {

    ClusterView info();

    List<PeerView> peers();

    PlacementView placement(String videoId, int virtualNodes);

    /** 当前处理任务数与每个节点的繁忙/空闲状态。 */
    ClusterWorkloadView workload();
}
