package com.bm.video.app.config;

import com.typesafe.config.Config;
import com.typesafe.config.ConfigFactory;
import com.bm.video.app.config.discovery.Endpoint;

import java.util.Map;

/** 把 application.yml 翻译成 Pekko HOCON：注册中心选择全部由 yml 驱动。 */
public final class PekkoHoconFactory {

    public static final String ZOOKEEPER_DISCOVERY_CLASS =
            "com.bm.video.discovery.ZookeeperServiceDiscovery";
    public static final String NACOS_DISCOVERY_CLASS =
            "com.bm.video.discovery.NacosServiceDiscovery";
    public static final String CONSUL_DISCOVERY_CLASS =
            "org.apache.pekko.discovery.consul.ConsulServiceDiscovery";

    private PekkoHoconFactory() {}

    public static Config build(PekkoProperties properties) {
        PekkoProperties.Discovery discovery = properties.getDiscovery();
        StringBuilder hocon = new StringBuilder()
                .append("pekko.actor.provider = cluster\n")
                .append("pekko.remote.artery.canonical.hostname = \"")
                .append(escape(properties.getRemotingHost())).append("\"\n")
                .append("pekko.remote.artery.canonical.port = ").append(properties.getRemotingPort()).append('\n')
                .append("pekko.cluster.min-nr-of-members = 1\n")
                .append("pekko.cluster.sharding.number-of-shards = ")
                .append(Math.max(1, properties.getShardCount())).append('\n')
                .append("pekko.actor.default-dispatcher.fork-join-executor.parallelism-max = 64\n");

        switch (discovery.getProvider()) {
            case zookeeper -> {
                PekkoProperties.Zookeeper zk = discovery.getZookeeper();
                hocon.append("pekko.discovery.method = zookeeper\n")
                        .append("pekko.discovery.zookeeper {\n")
                        .append("  class = \"").append(ZOOKEEPER_DISCOVERY_CLASS).append("\"\n")
                        .append("  connect-string = \"").append(escape(zk.getConnectString())).append("\"\n")
                        .append("  base-path = \"").append(escape(zk.getBasePath())).append("\"\n")
                        .append("  session-timeout-ms = ").append(zk.getSessionTimeoutMs()).append('\n')
                        .append("  connect-timeout-ms = ").append(zk.getConnectTimeoutMs()).append('\n')
                        .append("  retry-base-sleep-ms = ").append(zk.getRetryBaseSleepMs()).append('\n')
                        .append("  retry-max-retries = ").append(zk.getRetryMaxRetries()).append('\n')
                        .append("}\n");
            }
            case consul -> {
                PekkoProperties.Consul consul = discovery.getConsul();
                hocon.append("pekko.discovery.method = pekko-consul\n")
                        .append("pekko.discovery.pekko-consul {\n")
                        .append("  class = \"").append(CONSUL_DISCOVERY_CLASS).append("\"\n")
                        .append("  consul-host = \"").append(escape(consul.getHost())).append("\"\n")
                        .append("  consul-port = ").append(consul.getPort()).append('\n')
                        .append("  application-name-tag-prefix = \"")
                        .append(escape(consul.getApplicationNameTagPrefix())).append("\"\n")
                        .append("  application-pekko-management-port-tag-prefix = \"")
                        .append(escape(consul.getManagementPortTagPrefix())).append("\"\n")
                        .append("}\n");
            }
            case nacos -> {
                PekkoProperties.Nacos nacos = discovery.getNacos();
                hocon.append("pekko.discovery.method = nacos\n")
                        .append("pekko.discovery.nacos {\n")
                        .append("  class = \"").append(NACOS_DISCOVERY_CLASS).append("\"\n")
                        .append("  server-addr = \"").append(escape(nacos.getServerAddr())).append("\"\n")
                        .append("  namespace = \"").append(escape(nacos.getNamespace())).append("\"\n")
                        .append("  group-name = \"").append(escape(nacos.getGroupName())).append("\"\n")
                        .append("}\n");
            }
            case config -> hocon.append("pekko.discovery.method = config\n")
                    .append("pekko.discovery.config.services = ")
                    .append(servicesHocon(discovery.getStaticServices())).append('\n');
        }
        Config parsed = ConfigFactory.parseString(hocon.toString());
        return parsed.resolve().withFallback(ConfigFactory.load());
    }

    private static String servicesHocon(Map<String, java.util.List<Endpoint>> services) {
        StringBuilder sb = new StringBuilder("{");
        for (Map.Entry<String, java.util.List<Endpoint>> entry : services.entrySet()) {
            sb.append('"').append(escape(entry.getKey())).append("\" = { endpoints = [");
            if (entry.getValue() != null) {
                for (Endpoint endpoint : entry.getValue()) {
                    sb.append("{ host = \"").append(escape(endpoint.host()))
                            .append("\", port = ").append(endpoint.port()).append(" },");
                }
            }
            sb.append("] },");
        }
        return sb.append('}').toString();
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
