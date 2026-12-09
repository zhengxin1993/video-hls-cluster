package com.bm.video.domain;

import com.bm.video.domain.service.ConsistentHashRing;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConsistentHashRingTest {

    @Test
    void stableAndEvenlyDistributed() {
        List<String> nodes = List.of("10.0.0.1:25520", "10.0.0.2:25520", "10.0.0.3:25520");
        ConsistentHashRing ring = new ConsistentHashRing(nodes, 160);
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 3000; i++) keys.add("video-" + i);

        for (String key : keys.subList(0, 20)) {
            assertEquals(ring.ownerOf(key), ring.ownerOf(key), "同一个 key 必须稳定落同一节点");
        }
        Map<String, Integer> distribution = ring.distribution(keys);
        assertEquals(3, distribution.size());
        for (Integer count : distribution.values()) {
            assertTrue(count > 700 && count < 1300, "分布应大致均匀: " + distribution);
        }
    }
}
