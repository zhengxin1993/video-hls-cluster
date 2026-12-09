package com.bm.video.discovery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 通过 Nacos OpenAPI 注册实例并维持心跳，停机时注销。 */
public final class NacosServiceRegistry implements ServiceRegistry, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(NacosServiceRegistry.class);

    private final NacosEndpoints endpoints;
    private final String serviceName;
    private final String host;
    private final int port;
    private final long heartbeatIntervalMs;
    private final AtomicBoolean registered = new AtomicBoolean();
    private ScheduledExecutorService heartbeat;

    public NacosServiceRegistry(String serverAddr, String namespace, String groupName,
                                String serviceName, String host, int port, long heartbeatIntervalMs) {
        this.endpoints = new NacosEndpoints(serverAddr, namespace, groupName);
        this.serviceName = serviceName;
        this.host = host;
        this.port = port;
        this.heartbeatIntervalMs = Math.max(1000, heartbeatIntervalMs);
    }

    @Override
    public void register() {
        if (!registered.compareAndSet(false, true)) return;
        endpoints.register(serviceName, host, port);
        heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "nacos-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeat.scheduleWithFixedDelay(() -> {
            try {
                endpoints.heartbeat(serviceName, host, port);
            } catch (Exception e) {
                log.debug("nacos heartbeat failed: {}", e.getMessage());
            }
        }, heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);
        log.info("registered to nacos: {} -> {}:{}", endpoints.describe(), host, port);
    }

    @Override
    public void deregister() {
        if (!registered.get()) return;
        if (heartbeat != null) heartbeat.shutdownNow();
        try {
            endpoints.deregister(serviceName, host, port);
        } catch (Exception e) {
            log.warn("failed to deregister from nacos", e);
        } finally {
            registered.set(false);
        }
    }

    @Override
    public String describe() {
        return endpoints.describe() + ", service=" + serviceName + ", payload=" + host + ":" + port;
    }

    @Override
    public void close() {
        if (heartbeat != null) heartbeat.shutdownNow();
    }
}
