package com.bm.video.infrastructure.cluster;

import com.bm.video.application.port.ClusterQuery;
import com.bm.video.application.port.cluster.ClusterView;
import com.bm.video.application.port.cluster.ClusterWorkloadView;
import com.bm.video.application.port.cluster.NodeWorkloadView;
import com.bm.video.application.port.cluster.PeerView;
import com.bm.video.application.port.cluster.PlacementView;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.job.NodeJobAssignment;
import com.bm.video.domain.repository.NodeJobAssignmentRepository;
import com.bm.video.domain.service.ConsistentHashRing;
import org.apache.pekko.actor.Address;
import org.apache.pekko.actor.typed.ActorSystem;
import org.apache.pekko.actor.typed.javadsl.Adapter;
import org.apache.pekko.cluster.Cluster;
import org.apache.pekko.cluster.Member;
import org.apache.pekko.discovery.Lookup;
import org.apache.pekko.discovery.ServiceDiscovery;
import org.apache.pekko.discovery.ServiceDiscovery.ResolvedTarget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;

/** 集群可观测性与分布预览：成员列表、注册中心实例、videoId 归属。 */
public final class PekkoClusterQuery implements ClusterQuery {

    private static final Logger log = LoggerFactory.getLogger(PekkoClusterQuery.class);

    private final ActorSystem<?> system;
    private final ServiceDiscovery discovery;
    private final String provider;
    private final String serviceName;
    private final int shardCount;
    private final Duration lookupTimeout;
    private final NodeJobAssignmentRepository assignments;
    private final Supplier<AppConfig> config;

    public PekkoClusterQuery(ActorSystem<?> system, ServiceDiscovery discovery, String provider,
                             String serviceName, int shardCount, Duration lookupTimeout,
                             NodeJobAssignmentRepository assignments, Supplier<AppConfig> config) {
        this.system = system;
        this.discovery = discovery;
        this.provider = provider;
        this.serviceName = serviceName;
        this.shardCount = shardCount;
        this.lookupTimeout = lookupTimeout;
        this.assignments = assignments;
        this.config = config;
    }

    @Override
    public ClusterView info() {
        Cluster cluster = Cluster.get(Adapter.toClassic(system));
        Address self = cluster.selfAddress();
        Iterable<Member> members = cluster.state().getMembers();
        List<String> addresses = new ArrayList<>();
        for (Member member : members) {
            String host = member.address().host().isDefined() ? member.address().host().get() : "unknown";
            int port = member.address().port().isDefined()
                    ? ((Number) member.address().port().get()).intValue() : 0;
            addresses.add(host + ":" + port);
        }
        addresses.sort(String::compareTo);
        boolean joined = StreamSupport.stream(members.spliterator(), false)
                .anyMatch(m -> m.address().equals(self));
        return new ClusterView(system.name(), self.toString(), provider, serviceName, shardCount,
                addresses, joined);
    }

    @Override
    public List<PeerView> peers() {
        try {
            return discovery.lookup(Lookup.create(serviceName), lookupTimeout)
                    .toCompletableFuture()
                    .get(lookupTimeout.plusSeconds(2).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                    .getAddresses().stream()
                    .map(this::toPeer)
                    .toList();
        } catch (Exception e) {
            log.warn("discovery lookup failed: {}", e.getMessage());
            return List.of();
        }
    }

    private PeerView toPeer(ResolvedTarget target) {
        Integer port = target.getPort().isPresent()
                ? ((Number) target.getPort().get()).intValue() : null;
        return new PeerView(target.host(), port);
    }

    @Override
    public PlacementView placement(String videoId, int virtualNodes) {
        List<String> nodes = info().members();
        if (nodes.isEmpty()) {
            Address self = Cluster.get(Adapter.toClassic(system)).selfAddress();
            String host = self.host().isDefined() ? self.host().get() : "127.0.0.1";
            int port = self.port().isDefined() ? ((Number) self.port().get()).intValue() : 25520;
            nodes = List.of(host + ":" + port);
        }
        ConsistentHashRing ring = new ConsistentHashRing(nodes, Math.max(1, virtualNodes));
        List<String> sample = new ArrayList<>();
        for (int i = 0; i < 1000; i++) sample.add("video-" + i);
        Map<String, Integer> distribution = ring.distribution(sample);
        return new PlacementView(videoId, ring.ownerOf(videoId), distribution);
    }

    @Override
    public ClusterWorkloadView workload() {
        AppConfig current = config.get();
        int capacity = Math.max(1, current.getTranscode().getMaxConcurrentJobsPerNode());
        String strategy = current.getSharding().getStrategy().name();

        List<NodeJobAssignment> active = assignments.active();
        Map<String, Integer> jobsByNode = new HashMap<>();
        Map<String, Set<String>> videosByNode = new HashMap<>();
        Set<String> allVideos = new HashSet<>();
        for (NodeJobAssignment assignment : active) {
            String node = assignment.nodeId() == null ? "unknown" : assignment.nodeId();
            jobsByNode.merge(node, 1, Integer::sum);
            videosByNode.computeIfAbsent(node, ignored -> new HashSet<>()).add(assignment.assetId());
            allVideos.add(assignment.assetId());
        }

        List<String> members = new ArrayList<>(info().members());
        String selfNodeId = selfNodeId();
        Set<String> nodeIds = new LinkedHashSet<>(members);
        nodeIds.add(selfNodeId);
        nodeIds.addAll(jobsByNode.keySet());
        List<String> ordered = new ArrayList<>(nodeIds);
        ordered.sort(String::compareTo);

        List<NodeWorkloadView> nodes = new ArrayList<>();
        int busy = 0;
        int idle = 0;
        for (String nodeId : ordered) {
            int activeJobs = jobsByNode.getOrDefault(nodeId, 0);
            boolean member = members.contains(nodeId);
            String status = !member && activeJobs == 0 ? "OFFLINE" : (activeJobs > 0 ? "BUSY" : "IDLE");
            if ("BUSY".equals(status)) busy++;
            if ("IDLE".equals(status)) idle++;
            int loadPercent = Math.min(100, (int) Math.round(activeJobs * 100.0 / capacity));
            nodes.add(new NodeWorkloadView(nodeId, activeJobs,
                    videosByNode.getOrDefault(nodeId, Set.of()).size(), capacity, loadPercent,
                    status, nodeId.equals(selfNodeId), member));
        }
        return new ClusterWorkloadView(active.size(), allVideos.size(), busy, idle,
                strategy, capacity, nodes);
    }

    private String selfNodeId() {
        Address self = Cluster.get(Adapter.toClassic(system)).selfAddress();
        if (!self.host().isDefined()) return "local";
        int port = self.port().isDefined() ? ((Number) self.port().get()).intValue() : 0;
        return self.host().get() + ":" + port;
    }
}
