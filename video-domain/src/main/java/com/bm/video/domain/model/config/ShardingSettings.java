package com.bm.video.domain.model.config;

/** Pekko Cluster Sharding 的分片分配策略：运行时热更新，下一次分配/再平衡即生效。 */
public final class ShardingSettings {

    public enum Strategy {
        /** 加权平均：分片数按节点实时处理视频数加权，负载高的节点分到更少分片 */
        weighted_average,
        /** 最少分片：Pekko 经典策略，按分片数最少优先 */
        least_shards,
        /** 轮询：新分片依次落到不同节点 */
        round_robin
    }

    private Strategy strategy = Strategy.weighted_average;
    private int rebalanceThreshold = 5;
    private int maxSimultaneousRebalance = 1;
    /** 实时负载在加权评分中的权重；0 表示退化为最少分片。 */
    private double loadWeight = 1.0;

    public Strategy getStrategy() { return strategy; }
    public void setStrategy(Strategy strategy) { this.strategy = strategy == null ? Strategy.weighted_average : strategy; }
    public int getRebalanceThreshold() { return rebalanceThreshold; }
    public void setRebalanceThreshold(int rebalanceThreshold) { this.rebalanceThreshold = rebalanceThreshold; }
    public int getMaxSimultaneousRebalance() { return maxSimultaneousRebalance; }
    public void setMaxSimultaneousRebalance(int maxSimultaneousRebalance) { this.maxSimultaneousRebalance = maxSimultaneousRebalance; }
    public double getLoadWeight() { return loadWeight; }
    public void setLoadWeight(double loadWeight) { this.loadWeight = loadWeight; }

    public void validate() {
        if (strategy == null) throw new IllegalArgumentException("strategy 不能为空");
        if (rebalanceThreshold < 1 || rebalanceThreshold > 1000) {
            throw new IllegalArgumentException("rebalanceThreshold 需在 1 ~ 1000 之间");
        }
        if (maxSimultaneousRebalance < 1 || maxSimultaneousRebalance > 32) {
            throw new IllegalArgumentException("maxSimultaneousRebalance 需在 1 ~ 32 之间");
        }
        if (loadWeight < 0 || loadWeight > 100) {
            throw new IllegalArgumentException("loadWeight 需在 0 ~ 100 之间");
        }
    }
}
