package com.bm.video.infrastructure.cluster;

import com.bm.video.domain.model.config.ShardingSettings;
import org.apache.pekko.actor.ActorPath;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.Address;
import org.apache.pekko.cluster.sharding.ShardCoordinator;
import scala.collection.immutable.IndexedSeq;
import scala.concurrent.Future;
import scala.concurrent.Future$;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * 可运行时切换的 Pekko 分片分配策略。
 *
 * <p>策略对象在 ClusterSharding.init 时注册一次，但每次 allocateShard / rebalance 都重新读取
 * app_config.sharding，因此配置界面保存后无需重启。加权平均用「分片数 × (1 + 负载权重)」评分，
 * 负载来自各节点正在处理的视频数，负载越高越不容易再分到分片。</p>
 */
public final class ConfigurableShardAllocationStrategy
        extends ShardCoordinator.AbstractShardAllocationStrategy {

    private final Supplier<ShardingSettings> settings;
    private final IntSupplier capacity;
    private final Function<String, Integer> activeJobsByNode;
    private final AtomicInteger cursor = new AtomicInteger();

    public ConfigurableShardAllocationStrategy(Supplier<ShardingSettings> settings,
                                               IntSupplier capacity,
                                               Function<String, Integer> activeJobsByNode) {
        this.settings = settings;
        this.capacity = capacity;
        this.activeJobsByNode = activeJobsByNode;
    }

    @Override
    public Future<ActorRef> allocateShard(ActorRef requester, String shardId,
                                          Map<ActorRef, IndexedSeq<String>> currentShardAllocations) {
        if (currentShardAllocations.isEmpty()) return success(requester);
        ShardingSettings current = settings.get();
        List<ActorRef> regions = sortedRegions(currentShardAllocations);
        ActorRef chosen = switch (current.getStrategy()) {
            case round_robin -> regions.get(Math.floorMod(cursor.getAndIncrement(), regions.size()));
            case weighted_average -> lowestScore(regions, currentShardAllocations, current);
            case least_shards -> lowestShards(regions, currentShardAllocations);
        };
        return success(chosen == null ? requester : chosen);
    }

    @Override
    public Future<Set<String>> rebalance(Map<ActorRef, IndexedSeq<String>> currentShardAllocations,
                                         Set<String> rebalanceInProgress) {
        if (currentShardAllocations.size() < 2) return success(Set.of());
        ShardingSettings current = settings.get();
        if (rebalanceInProgress.size() >= current.getMaxSimultaneousRebalance()) return success(Set.of());

        List<ActorRef> regions = sortedRegions(currentShardAllocations);
        ActorRef hottest = null;
        ActorRef coldest = null;
        double hottestScore = Double.NEGATIVE_INFINITY;
        double coldestScore = Double.POSITIVE_INFINITY;
        for (ActorRef region : regions) {
            double score = score(region, currentShardAllocations.get(region).size(), current);
            if (score > hottestScore) { hottestScore = score; hottest = region; }
            if (score < coldestScore) { coldestScore = score; coldest = region; }
        }
        if (hottest == null || coldest == null || hottest.equals(coldest)) return success(Set.of());
        if (hottestScore - coldestScore < current.getRebalanceThreshold()) return success(Set.of());

        IndexedSeq<String> shards = currentShardAllocations.get(hottest);
        for (int i = 0; i < shards.size(); i++) {
            String shard = shards.apply(i);
            if (!rebalanceInProgress.contains(shard)) return success(Set.of(shard));
        }
        return success(Set.of());
    }

    private List<ActorRef> sortedRegions(Map<ActorRef, IndexedSeq<String>> allocations) {
        List<ActorRef> regions = new ArrayList<>(allocations.keySet());
        regions.sort(Comparator.comparing(this::nodeIdOf).thenComparing(ActorRef::toString));
        return regions;
    }

    private ActorRef lowestShards(List<ActorRef> regions,
                                  Map<ActorRef, IndexedSeq<String>> allocations) {
        ActorRef best = null;
        int fewest = Integer.MAX_VALUE;
        for (ActorRef region : regions) {
            int count = allocations.get(region).size();
            if (count < fewest) { fewest = count; best = region; }
        }
        return best;
    }

    private ActorRef lowestScore(List<ActorRef> regions,
                                 Map<ActorRef, IndexedSeq<String>> allocations,
                                 ShardingSettings current) {
        ActorRef best = null;
        double lowest = Double.POSITIVE_INFINITY;
        for (ActorRef region : regions) {
            double score = score(region, allocations.get(region).size(), current);
            if (score < lowest) { lowest = score; best = region; }
        }
        return best;
    }

    /** 加权平均分：分片数作为基数，节点实时负载按 loadWeight 放大或缩小。 */
    private double score(ActorRef region, int shardCount, ShardingSettings current) {
        if (current.getStrategy() != ShardingSettings.Strategy.weighted_average) {
            return shardCount;
        }
        int active = Math.max(0, activeJobsByNode.apply(nodeIdOf(region)));
        int cap = Math.max(1, capacity.getAsInt());
        return (shardCount + 1) * (1.0 + current.getLoadWeight() * active / (double) cap);
    }

    /** shard region 的 remoting 地址就是 job_execution.node_id，未入群时退化为 local。 */
    private String nodeIdOf(ActorRef region) {
        ActorPath path = region.path();
        Address address = path == null ? null : path.address();
        if (address == null || address.host().isEmpty()) return "local";
        String host = address.host().get();
        Object port = address.port().isDefined() ? address.port().get() : null;
        return host + ":" + (port instanceof Number n ? n.intValue() : 0);
    }

    private static <T> Future<T> success(T value) {
        return Future$.MODULE$.successful(value);
    }
}
