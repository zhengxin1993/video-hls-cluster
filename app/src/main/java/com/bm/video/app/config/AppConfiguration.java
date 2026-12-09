package com.bm.video.app.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typesafe.config.Config;
import com.bm.video.application.port.*;
import com.bm.video.application.service.*;
import com.bm.video.domain.model.config.StorageSettings;
import com.bm.video.domain.repository.*;
import com.bm.video.discovery.*;
import com.bm.video.infrastructure.actor.VideoJobGateway;
import com.bm.video.infrastructure.callback.RestCallbackPublisher;
import com.bm.video.infrastructure.cluster.ConfigChangeSubscriber;
import com.bm.video.infrastructure.cluster.ConfigurableShardAllocationStrategy;
import com.bm.video.infrastructure.cluster.PekkoClusterQuery;
import com.bm.video.infrastructure.cluster.PekkoConfigChangePublisher;
import com.bm.video.infrastructure.ffmpeg.BytedecoFfmpegSupport;
import com.bm.video.infrastructure.ffmpeg.FfmpegHlsSlicer;
import com.bm.video.infrastructure.persistence.*;
import com.bm.video.infrastructure.storage.S3ObjectStorage;
import com.bm.video.infrastructure.actor.protocol.Command;
import org.apache.pekko.actor.typed.ActorRef;
import org.apache.pekko.actor.typed.ActorSystem;
import org.apache.pekko.actor.typed.Props;
import org.apache.pekko.actor.typed.javadsl.Adapter;
import org.apache.pekko.actor.typed.javadsl.Behaviors;
import org.apache.pekko.discovery.Discovery;
import org.apache.pekko.discovery.ServiceDiscovery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.function.Supplier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

/** Spring 容器与 Pekko / 领域服务 / 基础设施适配器的唯一装配点。 */
@Configuration
@EnableConfigurationProperties({PekkoProperties.class, StorageProperties.class, PlaybackProperties.class})
public class AppConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AppConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    ObjectMapper jacksonObjectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }

    @Bean
    TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
        return new TransactionTemplate(transactionManager);
    }

    /** 从 JDBC 连接元数据自动识别 SQLite / MySQL，仓储与建表都使用同一方言。 */
    @Bean
    SqlDialect sqlDialect(DataSource dataSource) {
        SqlDialect dialect = SqlDialect.detect(dataSource);
        log.info("Database dialect detected: {}", dialect);
        return dialect;
    }

    @Bean
    UploadSessionRepository uploadSessionRepository(JdbcTemplate jdbc, TransactionTemplate tx, SqlDialect dialect) {
        return new JdbcUploadSessionRepository(jdbc, tx, dialect);
    }

    @Bean
    VideoAssetRepository videoAssetRepository(JdbcTemplate jdbc, SqlDialect dialect) {
        return new JdbcVideoAssetRepository(jdbc, dialect);
    }

    @Bean
    TranscodeJobRepository transcodeJobRepository(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper mapper,
                                                  SqlDialect dialect) {
        return new JdbcTranscodeJobRepository(jdbc, tx, mapper, dialect);
    }

    @Bean
    AppConfigRepository appConfigRepository(JdbcTemplate jdbc, ObjectMapper mapper, SqlDialect dialect) {
        JdbcAppConfigRepository repository = new JdbcAppConfigRepository(jdbc, mapper, dialect);
        SchemaInitializer.initialize(jdbc, dialect);
        return repository;
    }

    @Bean
    NodeJobAssignmentRepository nodeJobAssignmentRepository(JdbcTemplate jdbc, SqlDialect dialect) {
        return new JdbcNodeJobAssignmentRepository(jdbc, dialect);
    }

    /** 用 Pekko 实际解析出的 remoting 地址作为标识，和成员列表、分片 region 地址保持一致。 */
    @Bean
    NodeIdentity nodeIdentity(ActorSystem<Command> system) {
        org.apache.pekko.actor.Address self =
                org.apache.pekko.cluster.Cluster.get(Adapter.toClassic(system)).selfAddress();
        String host = self.host().isDefined() ? self.host().get() : "127.0.0.1";
        int port = self.port().isDefined() ? ((Number) self.port().get()).intValue() : 25520;
        String nodeId = host + ":" + port;
        return () -> nodeId;
    }

    @Bean
    Supplier<StorageSettings> storageDefaults(StorageProperties properties) {
        return properties::toStorageSettings;
    }

    @Bean
    ConfigChangePublisher configChangePublisher(ActorSystem<Command> system) {
        return new PekkoConfigChangePublisher(system);
    }

    @Bean
    ConfigApplicationService configApplicationService(AppConfigRepository repository,
                                                      Supplier<StorageSettings> storageDefaults,
                                                      WorkerPoolManager workerPool,
                                                      PekkoProperties properties,
                                                      ConfigChangePublisher publisher) {
        return new ConfigApplicationService(repository, storageDefaults, workerPool,
                properties::getWorkerParallelism, publisher);
    }

    /** 订阅集群配置变更；收到版本号后只做本地刷新，不回写库，避免广播风暴。 */
    @Bean
    ActorRef<String> configChangeSubscriber(ActorSystem<Command> system, ConfigApplicationService config) {
        org.apache.pekko.actor.ActorRef mediator =
                org.apache.pekko.cluster.pubsub.DistributedPubSub.get(Adapter.toClassic(system)).mediator();
        return system.systemActorOf(ConfigChangeSubscriber.create(mediator, config::refreshIfChanged),
                "config-change-subscriber", Props.empty());
    }

    @Bean
    ObjectStorage objectStorage(ConfigApplicationService config) {
        return new S3ObjectStorage(config);
    }

    @Bean
    FfmpegBinaryProvider ffmpegBinaryProvider(PekkoProperties properties) {
        return new BytedecoFfmpegSupport(properties.getFfmpegExecutable());
    }

    @Bean
    VideoProcessor videoProcessor(FfmpegBinaryProvider ffmpeg) {
        return new FfmpegHlsSlicer(ffmpeg);
    }

    @Bean
    CallbackPublisher callbackPublisher(ObjectMapper mapper, ConfigApplicationService config) {
        return new RestCallbackPublisher(mapper, config);
    }

    /** ffmpeg / S3 都是阻塞 IO，绝不能占用 Pekko dispatcher；大小由配置界面热更新。 */
    @Bean(name = "jobWorkerExecutor", destroyMethod = "shutdownNow")
    ThreadPoolExecutor jobWorkerExecutor(PekkoProperties properties) {
        return ThreadPoolWorkerPoolManager.createPool(properties.getWorkerParallelism());
    }

    @Bean
    WorkerPoolManager workerPoolManager(ThreadPoolExecutor jobWorkerExecutor) {
        return new ThreadPoolWorkerPoolManager(jobWorkerExecutor);
    }

    @Bean
    JobExecutionService jobExecutionService(TranscodeJobRepository jobs, ObjectStorage storage,
                                            VideoProcessor processor, FfmpegBinaryProvider ffmpeg,
                                            ConfigApplicationService config, CallbackPublisher callbacks,
                                            PlaybackProperties playback, NodeIdentity nodeIdentity,
                                            NodeJobAssignmentRepository assignments) {
        return new JobExecutionService(jobs, storage, processor, ffmpeg, config, callbacks,
                playback.normalizedBaseUrl(), nodeIdentity, assignments);
    }

    @Bean
    Config pekkoConfig(PekkoProperties properties) {
        Config config = PekkoHoconFactory.build(properties);
        log.info("Pekko provider={} shards={} remoting={}:{}",
                properties.getDiscovery().getProvider(), properties.getShardCount(),
                properties.getRemotingHost(), properties.getRemotingPort());
        return config;
    }

    @Bean(destroyMethod = "terminate")
    ActorSystem<Command> videoActorSystem(Config pekkoConfig, PekkoProperties properties) {
        return ActorSystem.create(Behaviors.empty(), properties.getActorSystemName(), pekkoConfig);
    }

    /** 注册中心不可用时不能拖垮启动，延迟到第一次真正查询时创建客户端。 */
    @Bean
    @Lazy
    ServiceDiscovery pekkoServiceDiscovery(ActorSystem<Command> system) {
        return Discovery.get(Adapter.toClassic(system)).discovery();
    }

    @Bean
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    ServiceRegistry serviceRegistry(PekkoProperties properties, RestClient.Builder restClientBuilder) {
        PekkoProperties.Discovery discovery = properties.getDiscovery();
        return switch (discovery.getProvider()) {
            case zookeeper -> {
                PekkoProperties.Zookeeper zk = discovery.getZookeeper();
                yield new ZookeeperServiceRegistry(zk.getConnectString(), zk.getBasePath(),
                        zk.getSessionTimeoutMs(), zk.getConnectTimeoutMs(),
                        zk.getRetryBaseSleepMs(), zk.getRetryMaxRetries(),
                        discovery.getServiceName(), properties.getAdvertiseHost(), properties.getAdvertisePort());
            }
            case consul -> {
                PekkoProperties.Consul consul = discovery.getConsul();
                yield new ConsulServiceRegistry(restClientBuilder, consul.getHost(), consul.getPort(),
                        discovery.getServiceName(),
                        properties.getAdvertiseHost(), properties.getAdvertisePort(),
                        consul.getApplicationNameTagPrefix(), consul.getManagementPortTagPrefix());
            }
            case nacos -> {
                PekkoProperties.Nacos nacos = discovery.getNacos();
                yield new NacosServiceRegistry(nacos.getServerAddr(), nacos.getNamespace(), nacos.getGroupName(),
                        discovery.getServiceName(), properties.getAdvertiseHost(), properties.getAdvertisePort(),
                        nacos.getHeartbeatIntervalMs());
            }
            case config -> new NoopServiceRegistry();
        };
    }

    @Bean
    ConfigurableShardAllocationStrategy shardAllocationStrategy(
            ConfigApplicationService config, NodeJobAssignmentRepository assignments) {
        return new ConfigurableShardAllocationStrategy(
                () -> config.current().getSharding(),
                () -> config.current().getTranscode().getMaxConcurrentJobsPerNode(),
                assignments::activeJobsByNode);
    }

    @Bean
    ClusterQuery clusterQuery(ActorSystem<Command> system,
                              ServiceDiscovery discovery, PekkoProperties properties,
                              NodeJobAssignmentRepository assignments, ConfigApplicationService config) {
        return new PekkoClusterQuery(system, discovery, properties.getDiscovery().getProvider().name(),
                properties.getDiscovery().getServiceName(), properties.getShardCount(),
                properties.getDiscovery().getLookupTimeout(), assignments, config::current);
    }

    @Bean
    JobScheduler jobScheduler(ActorSystem<Command> system, JobExecutionService execution,
                              ExecutorService jobWorkerExecutor, PekkoProperties properties,
                              ConfigurableShardAllocationStrategy allocationStrategy) {
        return new VideoJobGateway(system, execution, jobWorkerExecutor,
                properties.getAskTimeout(), allocationStrategy);
    }

    @Bean
    ClusterBootstrapper clusterBootstrapper(ActorSystem<Command> system,
                                            ServiceDiscovery discovery, ServiceRegistry registry,
                                            PekkoProperties properties, SqlDialect dialect) {
        return new ClusterBootstrapper(system, discovery, registry, properties, dialect);
    }

    @Bean
    UploadApplicationService uploadApplicationService(UploadSessionRepository sessions,
                                                      VideoAssetRepository assets, ObjectStorage storage,
                                                      ConfigApplicationService config) {
        return new UploadApplicationService(sessions, assets, storage, config);
    }

    @Bean
    ImportApplicationService importApplicationService(VideoAssetRepository assets,
                                                      TranscodeJobRepository jobs, JobScheduler scheduler,
                                                      ConfigApplicationService config) {
        return new ImportApplicationService(assets, jobs, scheduler, config);
    }

    @Bean
    JobQueryService jobQueryService(TranscodeJobRepository jobs, ObjectStorage objectStorage) {
        return new JobQueryService(jobs, objectStorage);
    }
}
