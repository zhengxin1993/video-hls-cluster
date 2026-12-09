package com.bm.video.discovery;

import com.typesafe.config.Config;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.apache.pekko.actor.ActorSystem;
import org.apache.pekko.discovery.Lookup;
import org.apache.pekko.discovery.ServiceDiscovery;
import org.apache.pekko.discovery.ServiceDiscovery.DiscoveryTimeoutException;
import org.apache.pekko.discovery.ServiceDiscovery.Resolved;
import org.apache.pekko.discovery.ServiceDiscovery.ResolvedTarget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import scala.Option;
import scala.concurrent.Future;
import scala.concurrent.Promise;
import scala.concurrent.duration.FiniteDuration;
import scala.jdk.javaapi.CollectionConverters;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/** Pekko Discovery 的 ZooKeeper 实现（官方无 ZK 模块，Curator 自研）。 */
public final class ZookeeperServiceDiscovery extends ServiceDiscovery {

    private static final Logger log = LoggerFactory.getLogger(ZookeeperServiceDiscovery.class);

    private final String basePath;
    private final CuratorFramework client;
    private final ExecutorService lookupExecutor;

    /** Pekko 通过反射调用该构造函数。 */
    public ZookeeperServiceDiscovery(ActorSystem system) {
        Config config = system.settings().config().getConfig("pekko.discovery.zookeeper");
        basePath = normalize(config.getString("base-path"));
        String connectString = config.getString("connect-string");
        client = CuratorFrameworkFactory.builder()
                .connectString(connectString)
                .sessionTimeoutMs(config.getInt("session-timeout-ms"))
                .connectionTimeoutMs(config.getInt("connect-timeout-ms"))
                .retryPolicy(new ExponentialBackoffRetry(config.getInt("retry-base-sleep-ms"),
                        config.getInt("retry-max-retries")))
                .build();
        client.start();
        AtomicInteger index = new AtomicInteger();
        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "zk-discovery-" + index.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        lookupExecutor = Executors.newCachedThreadPool(factory);
        log.info("ZooKeeper discovery ready: {} basePath={}", connectString, basePath);
    }

    @Override
    public Future<Resolved> lookup(Lookup lookup, FiniteDuration timeout) {
        Promise<Resolved> promise = Promise.apply();
        CompletableFuture<Resolved> future = CompletableFuture
                .supplyAsync(() -> doLookup(lookup.serviceName()), lookupExecutor)
                .orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS);
        future.whenComplete((resolved, error) -> {
            if (error == null) {
                promise.success(resolved);
                return;
            }
            Throwable cause = error instanceof CompletionException ? error.getCause() : error;
            if (cause instanceof TimeoutException) {
                promise.failure(new DiscoveryTimeoutException("zookeeper lookup timed out for "
                        + lookup.serviceName()));
            } else {
                promise.failure(cause);
            }
        });
        return promise.future();
    }

    private Resolved doLookup(String serviceName) {
        try {
            String servicePath = basePath + "/" + serviceName;
            List<String> children = client.getChildren().forPath(servicePath);
            List<ResolvedTarget> targets = new ArrayList<>();
            for (String child : children) {
                byte[] data = client.getData().forPath(servicePath + "/" + child);
                String payload = data == null ? child : new String(data, StandardCharsets.UTF_8).trim();
                int split = payload.lastIndexOf(':');
                if (split <= 0) continue;
                try {
                    String host = payload.substring(0, split);
                    int port = Integer.parseInt(payload.substring(split + 1));
                    targets.add(new ResolvedTarget(host, Option.<Object>apply(port), Option.<InetAddress>empty()));
                } catch (NumberFormatException e) {
                    log.warn("ignore malformed zk payload: {}", payload);
                }
            }
            return new Resolved(serviceName, CollectionConverters.asScala(targets).toList());
        } catch (Exception e) {
            throw new IllegalStateException("failed to lookup " + serviceName + " from ZooKeeper", e);
        }
    }

    private static String normalize(String path) {
        if (path == null || path.isBlank() || "/".equals(path)) return "";
        return path.startsWith("/") ? path.replaceAll("/+$", "") : "/" + path.replaceAll("/+$", "");
    }
}
