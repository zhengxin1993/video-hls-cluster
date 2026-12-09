package com.bm.video.app;

import com.typesafe.config.Config;
import com.bm.video.app.config.PekkoHoconFactory;
import com.bm.video.app.config.PekkoProperties;
import com.bm.video.app.config.discovery.Endpoint;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 验证 yml 属性到 Pekko HOCON 的映射，不启动 Spring / 注册中心。 */
class PekkoHoconFactoryTest {

    @Test
    void zookeeperMapping() {
        PekkoProperties p = PekkoProperties.defaults();
        p.getDiscovery().setProvider(PekkoProperties.Provider.zookeeper);
        p.getDiscovery().getZookeeper().setConnectString("zk1:2181,zk2:2181");
        Config c = PekkoHoconFactory.build(p);
        assertEquals("cluster", c.getString("pekko.actor.provider"));
        assertEquals("zookeeper", c.getString("pekko.discovery.method"));
        assertEquals(PekkoHoconFactory.ZOOKEEPER_DISCOVERY_CLASS,
                c.getString("pekko.discovery.zookeeper.class"));
        assertEquals("zk1:2181,zk2:2181", c.getString("pekko.discovery.zookeeper.connect-string"));
        assertEquals(25520, c.getInt("pekko.remote.artery.canonical.port"));
    }

    @Test
    void consulAndNacosMapping() {
        PekkoProperties consulConfig = PekkoProperties.defaults();
        consulConfig.getDiscovery().setProvider(PekkoProperties.Provider.consul);
        consulConfig.getDiscovery().getConsul().setHost("consul.local");
        Config c = PekkoHoconFactory.build(consulConfig);
        assertEquals("pekko-consul", c.getString("pekko.discovery.method"));
        assertEquals("consul.local", c.getString("pekko.discovery.pekko-consul.consul-host"));

        PekkoProperties nacosConfig = PekkoProperties.defaults();
        nacosConfig.getDiscovery().setProvider(PekkoProperties.Provider.nacos);
        nacosConfig.getDiscovery().getNacos().setServerAddr("http://nacos.local:8848");
        Config n = PekkoHoconFactory.build(nacosConfig);
        assertEquals("nacos", n.getString("pekko.discovery.method"));
        assertEquals(PekkoHoconFactory.NACOS_DISCOVERY_CLASS,
                n.getString("pekko.discovery.nacos.class"));
        assertEquals("http://nacos.local:8848", n.getString("pekko.discovery.nacos.server-addr"));
    }

    @Test
    void staticServicesMapping() {
        PekkoProperties p = PekkoProperties.defaults();
        p.setShardCount(64);
        p.getDiscovery().setStaticServices(Map.of("video-hls-cluster",
                List.of(new Endpoint("10.0.0.1", 8080))));
        Config c = PekkoHoconFactory.build(p);
        assertEquals("config", c.getString("pekko.discovery.method"));
        assertEquals(64, c.getInt("pekko.cluster.sharding.number-of-shards"));
        assertEquals("10.0.0.1",
                c.getConfigList("pekko.discovery.config.services.video-hls-cluster.endpoints")
                        .get(0).getString("host"));
    }
}
