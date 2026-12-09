package com.bm.video.app.config;

import com.bm.video.discovery.ServiceRegistry;
import com.bm.video.infrastructure.persistence.SqlDialect;
import org.apache.pekko.actor.Address;
import org.apache.pekko.actor.typed.ActorSystem;
import org.apache.pekko.actor.typed.javadsl.Adapter;
import org.apache.pekko.cluster.Cluster;
import org.apache.pekko.cluster.Member;
import org.apache.pekko.cluster.MemberStatus;
import org.apache.pekko.discovery.Lookup;
import org.apache.pekko.discovery.ServiceDiscovery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 集群自举：先注册当前实例，再通过 yml 指定的注册中心发现同伴，选择最小地址作为 seed 入群。
 * 所有节点对同一批实例会得到同一个 seed，避免各自成群；单节点退化为加入自身。
 */
public final class ClusterBootstrapper implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ClusterBootstrapper.class);

    private final ActorSystem<?> system;
    private final ServiceDiscovery discovery;
    private final ServiceRegistry registry;
    private final PekkoProperties properties;
    private final SqlDialect dialect;
    private final AtomicBoolean running = new AtomicBoolean();

    public ClusterBootstrapper(ActorSystem<?> system, ServiceDiscovery discovery,
                               ServiceRegistry registry, PekkoProperties properties,
                               SqlDialect dialect) {
        this.system = system;
        this.discovery = discovery;
        this.registry = registry;
        this.properties = properties;
        this.dialect = dialect;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) return;
        Cluster cluster = Cluster.get(Adapter.toClassic(system));
        // 必须在注册自己之前检查：SQLite 是节点本地库，和其他实例共存会导致配置/元数据不一致
        List<DiscoveredEndpoint> discovered = discoverEndpoints();
        rejectSqliteWithPeers(dialect, discovered,
                properties.getAdvertiseHost(), properties.getAdvertisePort());

        try {
            // 1. 先注册自己（幂等），否则 discovery 看不到自身
            registry.register();
            if (properties.getRegistrationDelayMs() > 0) {
                Thread.sleep(properties.getRegistrationDelayMs());
            }

            // 2. 用启动时发现的实例选 seed（Pekko 使用独立 remoting 端口）
            List<String> hosts = new ArrayList<>();
            for (DiscoveredEndpoint endpoint : discovered) hosts.add(endpoint.host());
            hosts.add(properties.getRemotingHost());
            hosts.sort(String::compareTo);
            String seedHost = hosts.get(0);

            Address self = cluster.selfAddress();
            Address seed = Address.apply(self.protocol(), system.name(), seedHost, properties.getRemotingPort());
            log.info("joining Pekko cluster: self={} seed={} discovered={}", self, seed, hosts);
            cluster.join(seed);

            awaitJoin(cluster, properties.getJoinTimeout());
        } catch (Exception e) {
            log.warn("cluster bootstrap degraded, joining self: {}", e.getMessage());
            try {
                cluster.join(cluster.selfAddress());
            } catch (Exception inner) {
                log.error("failed to join self", inner);
            }
        }
    }

    private List<DiscoveredEndpoint> discoverEndpoints() {
        List<DiscoveredEndpoint> endpoints = new ArrayList<>();
        PekkoProperties.Discovery cfg = properties.getDiscovery();
        try {
            if (cfg.getProvider() == PekkoProperties.Provider.config) {
                cfg.getStaticServices().values().stream().flatMap(List::stream)
                        .forEach(endpoint -> endpoints.add(new DiscoveredEndpoint(endpoint.host(), endpoint.port())));
            } else {
                discovery.lookup(Lookup.create(cfg.getServiceName()), cfg.getLookupTimeout())
                        .toCompletableFuture()
                        .get(cfg.getLookupTimeout().plusSeconds(2).toMillis(),
                                java.util.concurrent.TimeUnit.MILLISECONDS)
                        .getAddresses().forEach(target -> {
                            int port = target.getPort().isPresent()
                                    ? ((Number) target.getPort().get()).intValue() : -1;
                            endpoints.add(new DiscoveredEndpoint(target.host(), port));
                        });
            }
        } catch (Exception e) {
            log.warn("discovery lookup failed during bootstrap: {}", e.getMessage());
        }
        return endpoints;
    }

    /** SQLite 只允许单节点；发现其他实例时直接拒绝启动，避免每个节点各用一份元数据。 */
    static void rejectSqliteWithPeers(SqlDialect dialect, List<DiscoveredEndpoint> discovered,
                                      String selfHost, int selfPort) {
        if (dialect != SqlDialect.SQLITE) return;
        List<DiscoveredEndpoint> peers = discovered.stream()
                .filter(endpoint -> !endpoint.isSelf(selfHost, selfPort))
                .toList();
        if (peers.isEmpty()) return;
        throw new IllegalStateException(
                "本地数据库是 SQLite，但注册中心已有其他实例 " + peers
                        + "；集群模式必须使用共享 MySQL，请切换 mysql profile / VIDEO_DB_URL，"
                        + "或先清理注册中心实例后再以 SQLite 单节点启动");
    }

    /** 注册中心返回的地址；port 为管理端口，和 Pekko remoting 端口不同。 */
    record DiscoveredEndpoint(String host, int port) {
        boolean isSelf(String selfHost, int selfPort) {
            if (host == null || selfHost == null || !host.equalsIgnoreCase(selfHost)) return false;
            return port <= 0 || selfPort <= 0 || port == selfPort;
        }

        @Override
        public String toString() {
            return host + ":" + (port > 0 ? port : "?");
        }
    }

    private void awaitJoin(Cluster cluster, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            boolean up = false;
            for (Member member : cluster.state().getMembers()) {
                if (member.status() == MemberStatus.up()
                        && member.address().equals(cluster.selfAddress())) {
                    up = true;
                    break;
                }
            }
            if (up) {
                log.info("Pekko cluster joined: {} members={}", cluster.selfAddress(),
                        java.util.stream.StreamSupport.stream(
                                cluster.state().getMembers().spliterator(), false).count());
                return;
            }
            Thread.sleep(200);
        }
        log.warn("cluster join timed out after {}; sharding will still converge when peers appear", timeout);
    }

    @Override
    public void stop() {
        running.set(false);
        try {
            registry.deregister();
        } catch (Exception e) {
            log.warn("deregister failed", e);
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        // 在所有普通 bean 启动后、Web 端口就绪前执行
        return Integer.MAX_VALUE - 100;
    }
}
