package com.bm.video.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 虚拟节点一致性哈希环。
 *
 * <p>用途：把 videoId/jobId 稳定映射到集群成员，用于分布预览与负载均衡校验。
 * 真正的任务投递由 Pekko Cluster Sharding 完成（entityId=jobId，天然均匀且单实例）。</p>
 */
public final class ConsistentHashRing {

    private final TreeMap<Long, String> ring = new TreeMap<>();
    private final List<String> nodes;

    public ConsistentHashRing(List<String> nodes, int virtualNodesPerNode) {
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("at least one node is required");
        }
        this.nodes = List.copyOf(new ArrayList<>(nodes));
        int replicas = Math.max(1, virtualNodesPerNode);
        for (String node : this.nodes) {
            for (int i = 0; i < replicas; i++) {
                ring.put(hash(node + "#" + i), node);
            }
        }
    }

    public String ownerOf(String key) {
        if (key == null || key.isBlank()) return nodes.get(0);
        long h = hash(key);
        Map.Entry<Long, String> entry = ring.ceilingEntry(h);
        return (entry == null ? ring.firstEntry() : entry).getValue();
    }

    /** 统计一批 key 的分布，配置界面用它验证「是否均匀」。 */
    public Map<String, Integer> distribution(List<String> keys) {
        Map<String, Integer> stats = new java.util.LinkedHashMap<>();
        for (String node : nodes) stats.put(node, 0);
        for (String key : keys) stats.merge(ownerOf(key), 1, Integer::sum);
        return stats;
    }

    private static long hash(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            long h = 0;
            for (int i = 0; i < 8; i++) h = (h << 8) | (bytes[i] & 0xFFL);
            return h;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }
}
