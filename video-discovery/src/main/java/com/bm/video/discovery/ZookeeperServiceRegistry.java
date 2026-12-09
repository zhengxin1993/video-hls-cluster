package com.bm.video.discovery;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.apache.zookeeper.CreateMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Curator 临时节点注册：进程退出后节点自动消失，天然支持实例动态上下线。 */
public final class ZookeeperServiceRegistry implements ServiceRegistry, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ZookeeperServiceRegistry.class);

    private final CuratorFramework client;
    private final String servicePath;
    private final String payload;
    private final String connectString;
    private final AtomicBoolean registered = new AtomicBoolean();
    private String nodePath;

    public ZookeeperServiceRegistry(String connectString, String basePath, int sessionTimeoutMs,
                                    int connectTimeoutMs, int retryBaseSleepMs, int retryMaxRetries,
                                    String serviceName, String host, int port) {
        this.connectString = connectString;
        String root = basePath == null || basePath.isBlank() || "/".equals(basePath)
                ? "" : (basePath.startsWith("/") ? basePath.replaceAll("/+$", "") : "/" + basePath.replaceAll("/+$", ""));
        this.servicePath = root + "/" + serviceName;
        this.payload = host + ":" + port;
        this.client = CuratorFrameworkFactory.builder()
                .connectString(connectString)
                .sessionTimeoutMs(sessionTimeoutMs)
                .connectionTimeoutMs(connectTimeoutMs)
                .retryPolicy(new ExponentialBackoffRetry(Math.max(100, retryBaseSleepMs),
                        Math.max(1, retryMaxRetries)))
                .build();
        client.start();
    }

    @Override
    public void register() {
        if (!registered.compareAndSet(false, true)) return;
        try {
            nodePath = servicePath + "/" + payload + "_" + UUID.randomUUID();
            client.create().creatingParentsIfNeeded().withMode(CreateMode.EPHEMERAL)
                    .forPath(nodePath, payload.getBytes(StandardCharsets.UTF_8));
            log.info("registered to zookeeper: {} -> {} ({})", connectString, servicePath, payload);
        } catch (Exception e) {
            registered.set(false);
            throw new IllegalStateException("failed to register service in ZooKeeper", e);
        }
    }

    @Override
    public void deregister() {
        if (!registered.get()) return;
        try {
            if (nodePath != null) client.delete().forPath(nodePath);
        } catch (Exception e) {
            log.warn("failed to deregister from zookeeper: {}", nodePath, e);
        } finally {
            registered.set(false);
        }
    }

    @Override
    public String describe() {
        return "zookeeper { connectString=" + connectString + ", path=" + servicePath + ", payload=" + payload + " }";
    }

    @Override
    public void close() {
        client.close();
    }
}
