package com.bm.video.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Nacos 开放 API 的轻量封装，避免引入完整 nacos-client 依赖。 */
public final class NacosEndpoints {

    private final String baseUrl;
    private final String namespace;
    private final String groupName;
    private final RestClient client;

    public NacosEndpoints(String serverAddr, String namespace, String groupName) {
        String addr = serverAddr == null || serverAddr.isBlank() ? "http://127.0.0.1:8848" : serverAddr.trim();
        if (!addr.startsWith("http://") && !addr.startsWith("https://")) addr = "http://" + addr;
        addr = addr.replaceAll("/+$", "");
        this.baseUrl = addr.endsWith("/nacos") ? addr : addr + "/nacos";
        this.namespace = namespace == null || namespace.isBlank() ? "public" : namespace;
        this.groupName = groupName == null || groupName.isBlank() ? "DEFAULT_GROUP" : groupName;
        this.client = RestClient.builder().baseUrl(baseUrl).build();
    }

    public JsonNode list(String serviceName) {
        String uri = "/v1/ns/instance/list?serviceName=" + enc(serviceName)
                + "&groupName=" + enc(groupName) + "&namespaceId=" + enc(namespace);
        JsonNode body = client.get().uri(uri).retrieve().body(JsonNode.class);
        return body == null ? com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode() : body;
    }

    public void register(String serviceName, String host, int port) {
        client.post().uri(instanceUri("/v1/ns/instance", serviceName, host, port)
                + "&ephemeral=true&healthy=true")
                .retrieve().toBodilessEntity();
    }

    public void heartbeat(String serviceName, String host, int port) {
        client.put().uri("/v1/ns/instance/beat?serviceName=" + enc(serviceName)
                        + "&groupName=" + enc(groupName) + "&namespaceId=" + enc(namespace)
                        + "&ip=" + enc(host) + "&port=" + port)
                .retrieve().toBodilessEntity();
    }

    public void deregister(String serviceName, String host, int port) {
        client.delete().uri(instanceUri("/v1/ns/instance", serviceName, host, port))
                .retrieve().toBodilessEntity();
    }

    private String instanceUri(String path, String serviceName, String host, int port) {
        return path + "?serviceName=" + enc(serviceName) + "&groupName=" + enc(groupName)
                + "&namespaceId=" + enc(namespace) + "&ip=" + enc(host) + "&port=" + port;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    public String describe() {
        return "nacos { " + baseUrl + ", namespace=" + namespace + ", group=" + groupName + " }";
    }
}
