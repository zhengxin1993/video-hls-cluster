package com.bm.video.discovery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** 用 Consul HTTP API 注册实例；发现侧由官方 pekko-discovery-consul 负责。 */
public final class ConsulServiceRegistry implements ServiceRegistry {

    private static final Logger log = LoggerFactory.getLogger(ConsulServiceRegistry.class);

    private final RestClient restClient;
    private final String baseUrl;
    private final String instanceId;
    private final Map<String, Object> registration;
    private final AtomicBoolean registered = new AtomicBoolean();

    public ConsulServiceRegistry(RestClient.Builder builder, String consulHost, int consulPort,
                                 String serviceName, String host, int port,
                                 String nameTagPrefix, String managementPortTagPrefix) {
        this.baseUrl = "http://" + consulHost + ":" + consulPort;
        this.restClient = builder.baseUrl(baseUrl).build();
        this.instanceId = serviceName + "-" + UUID.randomUUID();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ID", instanceId);
        body.put("Name", serviceName);
        body.put("Address", host);
        body.put("Port", port);
        // Pekko 官方 consul discovery 用 tag = applicationNameTagPrefix + lookup.serviceName 匹配服务，
        // 因此这里必须写 serviceName，写 actorSystemName 会导致发现结果恒为空。
        body.put("Tags", List.of(nameTagPrefix + serviceName, managementPortTagPrefix + port));
        this.registration = Map.copyOf(body);
    }

    @Override
    public void register() {
        if (!registered.compareAndSet(false, true)) return;
        try {
            restClient.put().uri("/v1/agent/service/register").body(registration)
                    .retrieve().toBodilessEntity();
            log.info("registered to consul: {} ({})", baseUrl, registration.get("Name"));
        } catch (Exception e) {
            registered.set(false);
            throw new IllegalStateException("failed to register service in Consul at " + baseUrl, e);
        }
    }

    @Override
    public void deregister() {
        if (!registered.get()) return;
        try {
            restClient.put().uri("/v1/agent/service/deregister/{id}", instanceId)
                    .retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("failed to deregister from consul: {}", instanceId, e);
        } finally {
            registered.set(false);
        }
    }

    @Override
    public String describe() {
        return "consul { " + baseUrl + ", service=" + registration.get("Name")
                + ", instanceId=" + instanceId + " }";
    }
}
