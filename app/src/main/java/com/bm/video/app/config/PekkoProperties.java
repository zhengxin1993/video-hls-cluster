package com.bm.video.app.config;

import com.bm.video.app.config.discovery.Endpoint;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 启动期参数：集群、注册中心、ffmpeg。运行时业务配置在 SQLite，由配置界面维护。 */
@ConfigurationProperties(prefix = "app.cluster")
public final class PekkoProperties {

    private String actorSystemName = "video-hls-system";
    private String remotingHost = "127.0.0.1";
    private int remotingPort = 25520;
    private int shardCount = 32;
    private Duration askTimeout = Duration.ofSeconds(30);
    private int workerParallelism = 4;
    private String advertiseHost = "127.0.0.1";
    private int advertisePort = 8080;
    private String workDirectory = "./work";
    private String ffmpegExecutable = "";
    private Duration joinTimeout = Duration.ofSeconds(20);
    private long registrationDelayMs = 800;
    private Discovery discovery = new Discovery();

    public enum Provider {
        /** Pekko 内置静态服务列表，本地开发无需注册中心 */
        config,
        /** Curator 自研 Discovery + 临时节点注册 */
        zookeeper,
        /** 官方 pekko-discovery-consul + HTTP 注册 */
        consul,
        /** Nacos OpenAPI 发现 + 注册 + 心跳 */
        nacos
    }

    public static final class Discovery {
        private Provider provider = Provider.config;
        private String serviceName = "video-hls-cluster";
        private Duration lookupTimeout = Duration.ofSeconds(3);
        private Zookeeper zookeeper = new Zookeeper();
        private Consul consul = new Consul();
        private Nacos nacos = new Nacos();
        private Map<String, List<Endpoint>> staticServices = new LinkedHashMap<>();

        public Provider getProvider() { return provider; }
        public void setProvider(Provider provider) { this.provider = provider; }
        public String getServiceName() { return serviceName; }
        public void setServiceName(String serviceName) { this.serviceName = serviceName; }
        public Duration getLookupTimeout() { return lookupTimeout; }
        public void setLookupTimeout(Duration lookupTimeout) { this.lookupTimeout = lookupTimeout; }
        public Zookeeper getZookeeper() { return zookeeper; }
        public void setZookeeper(Zookeeper zookeeper) { this.zookeeper = zookeeper; }
        public Consul getConsul() { return consul; }
        public void setConsul(Consul consul) { this.consul = consul; }
        public Nacos getNacos() { return nacos; }
        public void setNacos(Nacos nacos) { this.nacos = nacos; }
        public Map<String, List<Endpoint>> getStaticServices() { return staticServices; }
        public void setStaticServices(Map<String, List<Endpoint>> staticServices) {
            this.staticServices = staticServices == null ? new LinkedHashMap<>() : staticServices;
        }
    }

    public static final class Zookeeper {
        private String connectString = "127.0.0.1:2181";
        private String basePath = "/services";
        private int sessionTimeoutMs = 15000;
        private int connectTimeoutMs = 5000;
        private int retryBaseSleepMs = 300;
        private int retryMaxRetries = 3;

        public String getConnectString() { return connectString; }
        public void setConnectString(String connectString) { this.connectString = connectString; }
        public String getBasePath() { return basePath; }
        public void setBasePath(String basePath) { this.basePath = basePath; }
        public int getSessionTimeoutMs() { return sessionTimeoutMs; }
        public void setSessionTimeoutMs(int sessionTimeoutMs) { this.sessionTimeoutMs = sessionTimeoutMs; }
        public int getConnectTimeoutMs() { return connectTimeoutMs; }
        public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
        public int getRetryBaseSleepMs() { return retryBaseSleepMs; }
        public void setRetryBaseSleepMs(int retryBaseSleepMs) { this.retryBaseSleepMs = retryBaseSleepMs; }
        public int getRetryMaxRetries() { return retryMaxRetries; }
        public void setRetryMaxRetries(int retryMaxRetries) { this.retryMaxRetries = retryMaxRetries; }
    }

    public static final class Consul {
        private String host = "127.0.0.1";
        private int port = 8500;
        private String applicationNameTagPrefix = "system:";
        private String managementPortTagPrefix = "pekko-management-port:";

        public String getHost() { return host; }
        public void setHost(String host) { this.host = host; }
        public int getPort() { return port; }
        public void setPort(int port) { this.port = port; }
        public String getApplicationNameTagPrefix() { return applicationNameTagPrefix; }
        public void setApplicationNameTagPrefix(String applicationNameTagPrefix) { this.applicationNameTagPrefix = applicationNameTagPrefix; }
        public String getManagementPortTagPrefix() { return managementPortTagPrefix; }
        public void setManagementPortTagPrefix(String managementPortTagPrefix) { this.managementPortTagPrefix = managementPortTagPrefix; }
    }

    public static final class Nacos {
        private String serverAddr = "http://127.0.0.1:8848";
        private String namespace = "public";
        private String groupName = "DEFAULT_GROUP";
        private long heartbeatIntervalMs = 5000;

        public String getServerAddr() { return serverAddr; }
        public void setServerAddr(String serverAddr) { this.serverAddr = serverAddr; }
        public String getNamespace() { return namespace; }
        public void setNamespace(String namespace) { this.namespace = namespace; }
        public String getGroupName() { return groupName; }
        public void setGroupName(String groupName) { this.groupName = groupName; }
        public long getHeartbeatIntervalMs() { return heartbeatIntervalMs; }
        public void setHeartbeatIntervalMs(long heartbeatIntervalMs) { this.heartbeatIntervalMs = heartbeatIntervalMs; }
    }

    public static PekkoProperties defaults() {
        return new PekkoProperties();
    }

    public static List<Endpoint> endpoints(Endpoint... endpoints) {
        List<Endpoint> list = new ArrayList<>();
        for (Endpoint e : endpoints) list.add(e);
        return list;
    }

    public String getActorSystemName() { return actorSystemName; }
    public void setActorSystemName(String actorSystemName) { this.actorSystemName = actorSystemName; }
    public String getRemotingHost() { return remotingHost; }
    public void setRemotingHost(String remotingHost) { this.remotingHost = remotingHost; }
    public int getRemotingPort() { return remotingPort; }
    public void setRemotingPort(int remotingPort) { this.remotingPort = remotingPort; }
    public int getShardCount() { return shardCount; }
    public void setShardCount(int shardCount) { this.shardCount = shardCount; }
    public Duration getAskTimeout() { return askTimeout; }
    public void setAskTimeout(Duration askTimeout) { this.askTimeout = askTimeout; }
    public int getWorkerParallelism() { return workerParallelism; }
    public void setWorkerParallelism(int workerParallelism) { this.workerParallelism = workerParallelism; }
    public String getAdvertiseHost() { return advertiseHost; }
    public void setAdvertiseHost(String advertiseHost) { this.advertiseHost = advertiseHost; }
    public int getAdvertisePort() { return advertisePort; }
    public void setAdvertisePort(int advertisePort) { this.advertisePort = advertisePort; }
    public String getWorkDirectory() { return workDirectory; }
    public void setWorkDirectory(String workDirectory) { this.workDirectory = workDirectory; }
    public String getFfmpegExecutable() { return ffmpegExecutable; }
    public void setFfmpegExecutable(String ffmpegExecutable) { this.ffmpegExecutable = ffmpegExecutable; }
    public Duration getJoinTimeout() { return joinTimeout; }
    public void setJoinTimeout(Duration joinTimeout) { this.joinTimeout = joinTimeout; }
    public long getRegistrationDelayMs() { return registrationDelayMs; }
    public void setRegistrationDelayMs(long registrationDelayMs) { this.registrationDelayMs = registrationDelayMs; }
    public Discovery getDiscovery() { return discovery; }
    public void setDiscovery(Discovery discovery) { this.discovery = discovery == null ? new Discovery() : discovery; }
}
