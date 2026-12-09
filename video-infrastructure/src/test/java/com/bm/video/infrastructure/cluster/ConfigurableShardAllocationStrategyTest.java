package com.bm.video.infrastructure.cluster;

import com.bm.video.domain.model.config.ShardingSettings;
import org.apache.pekko.actor.ActorPath;
import org.apache.pekko.actor.ActorRef;
import org.junit.jupiter.api.Test;
import scala.collection.immutable.IndexedSeq;
import scala.collection.immutable.Vector$;
import scala.concurrent.Await$;
import scala.concurrent.Future;
import scala.concurrent.duration.Duration$;
import scala.jdk.javaapi.CollectionConverters;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 三种分片策略的选择行为；用带 remoting 地址的 ActorRef 桩模拟两个 shard region。 */
class ConfigurableShardAllocationStrategyTest {

    private static final String NODE_A = "127.0.0.1:25520";
    private static final String NODE_B = "127.0.0.1:25521";

    @Test
    void weightedAveragePrefersLessLoadedNode() {
        ShardingSettings settings = new ShardingSettings();
        assertEquals(ShardingSettings.Strategy.weighted_average, settings.getStrategy());
        ConfigurableShardAllocationStrategy strategy = strategy(settings, node ->
                NODE_A.equals(node) ? 2 : 0);

        ActorRef chosen = await(strategy.allocateShard(requester(), "shard-9",
                allocations(shards("s1"), shards("s2"))));
        assertEquals(NODE_B, nodeId(chosen));
    }

    @Test
    void leastShardsIgnoresLiveLoad() {
        ShardingSettings settings = new ShardingSettings();
        settings.setStrategy(ShardingSettings.Strategy.least_shards);
        ConfigurableShardAllocationStrategy strategy = strategy(settings, node -> 99);

        ActorRef chosen = await(strategy.allocateShard(requester(), "shard-9",
                allocations(shards("s1"), shards("s2", "s3"))));
        assertEquals(NODE_A, nodeId(chosen));
    }

    @Test
    void roundRobinAlternatesRegions() {
        ShardingSettings settings = new ShardingSettings();
        settings.setStrategy(ShardingSettings.Strategy.round_robin);
        ConfigurableShardAllocationStrategy strategy = strategy(settings, node -> 0);
        Map<ActorRef, IndexedSeq<String>> current = allocations(shards("s1"), shards("s2"));

        assertEquals(NODE_A, nodeId(await(strategy.allocateShard(requester(), "shard-9", current))));
        assertEquals(NODE_B, nodeId(await(strategy.allocateShard(requester(), "shard-10", current))));
    }

    @Test
    void rebalanceMovesShardFromHottestNode() {
        ShardingSettings settings = new ShardingSettings();
        settings.setRebalanceThreshold(1);
        ConfigurableShardAllocationStrategy strategy = strategy(settings,
                node -> NODE_A.equals(node) ? 2 : 0);

        Set<String> moved = await(strategy.rebalance(
                allocations(shards("s1", "s2", "s3", "s4", "s5"), shards("s6")), Set.of()));
        assertEquals(1, moved.size());
        assertTrue(List.of("s1", "s2", "s3", "s4", "s5").contains(moved.iterator().next()));
    }

    @Test
    void settingsTakeEffectWithoutRecreatingStrategy() {
        ShardingSettings settings = new ShardingSettings();
        ConfigurableShardAllocationStrategy strategy = strategy(settings,
                node -> NODE_A.equals(node) ? 2 : 0);
        Map<ActorRef, IndexedSeq<String>> current = allocations(shards("s1"), shards("s2"));

        assertEquals(NODE_B, nodeId(await(strategy.allocateShard(requester(), "shard-9", current))));
        settings.setStrategy(ShardingSettings.Strategy.least_shards);
        assertEquals(NODE_A, nodeId(await(strategy.allocateShard(requester(), "shard-9", current))));
    }

    private static ConfigurableShardAllocationStrategy strategy(ShardingSettings settings,
                                                                java.util.function.Function<String, Integer> load) {
        return new ConfigurableShardAllocationStrategy(() -> settings, () -> 2, load);
    }

    private static Map<ActorRef, IndexedSeq<String>> allocations(IndexedSeq<String> a, IndexedSeq<String> b) {
        Map<ActorRef, IndexedSeq<String>> map = new LinkedHashMap<>();
        map.put(region(NODE_A), a);
        map.put(region(NODE_B), b);
        return map;
    }

    private static IndexedSeq<String> shards(String... values) {
        return Vector$.MODULE$.from(CollectionConverters.asScala(Arrays.asList(values)));
    }

    private static ActorRef region(String address) {
        ActorPath path = ActorPath.fromString(
                "pekko://video-hls-system@" + address + "/system/sharding/video-job");
        return new ActorRef() {
            @Override public ActorPath path() { return path; }
            @Override public void $bang(Object message, ActorRef sender) { }
            @Override public boolean isTerminated() { return false; }
        };
    }

    private static ActorRef requester() {
        return region(NODE_A);
    }

    private static String nodeId(ActorRef ref) {
        return ref.path().address().host().get() + ":" + ref.path().address().port().get();
    }

    private static <T> T await(Future<T> future) {
        try {
            return Await$.MODULE$.result(future, Duration$.MODULE$.create(2, TimeUnit.SECONDS));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
