package com.bm.video.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.typesafe.config.Config;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Pekko Discovery 的 Nacos 实现（HTTP OpenAPI，与注册器共用 NacosEndpoints）。 */
public final class NacosServiceDiscovery extends ServiceDiscovery {

    private static final Logger log = LoggerFactory.getLogger(NacosServiceDiscovery.class);

    private final NacosEndpoints endpoints;
    private final ExecutorService lookupExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "nacos-discovery");
        t.setDaemon(true);
        return t;
    });

    /** Pekko 通过反射调用该构造函数。 */
    public NacosServiceDiscovery(ActorSystem system) {
        Config config = system.settings().config().getConfig("pekko.discovery.nacos");
        endpoints = new NacosEndpoints(config.getString("server-addr"),
                config.hasPath("namespace") ? config.getString("namespace") : "public",
                config.hasPath("group-name") ? config.getString("group-name") : "DEFAULT_GROUP");
        log.info("Nacos discovery ready: {}", endpoints.describe());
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
                promise.failure(new DiscoveryTimeoutException("nacos lookup timed out for "
                        + lookup.serviceName()));
            } else {
                promise.failure(cause);
            }
        });
        return promise.future();
    }

    private Resolved doLookup(String serviceName) {
        JsonNode hosts = endpoints.list(serviceName).path("hosts");
        List<ResolvedTarget> targets = new ArrayList<>();
        if (hosts.isArray()) {
            for (JsonNode host : hosts) {
                if (!host.path("healthy").asBoolean(true) || !host.path("enabled").asBoolean(true)) continue;
                String ip = host.path("ip").asText(null);
                int port = host.path("port").asInt(0);
                if (ip == null || port <= 0) continue;
                targets.add(new ResolvedTarget(ip, Option.<Object>apply(port), Option.<InetAddress>empty()));
            }
        }
        return new Resolved(serviceName, CollectionConverters.asScala(targets).toList());
    }
}
