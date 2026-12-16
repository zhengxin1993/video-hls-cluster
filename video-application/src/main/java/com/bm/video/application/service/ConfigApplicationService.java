package com.bm.video.application.service;

import com.bm.video.application.port.ConfigChangePublisher;
import com.bm.video.application.port.WorkerPoolManager;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.config.ClusterSettings;
import com.bm.video.domain.model.config.StorageSettings;
import com.bm.video.domain.repository.AppConfigRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** 运行时配置用例：整份配置以 JSON 落库，缓存一份供各适配器读取。 */
public final class ConfigApplicationService {

    private static final Logger log = LoggerFactory.getLogger(ConfigApplicationService.class);

    private final AppConfigRepository repository;
    private final Supplier<StorageSettings> storageDefaults;
    private final WorkerPoolManager workerPool;
    private final ConfigChangePublisher publisher;
    private final AtomicReference<AppConfig> cache = new AtomicReference<>();

    /** 兼容不关心线程池与广播的调用方（例如单测）。 */
    public ConfigApplicationService(AppConfigRepository repository, Supplier<StorageSettings> storageDefaults) {
        this(repository, storageDefaults, size -> { }, () -> ClusterSettings.DEFAULT_WORKER_PARALLELISM,
                revision -> { });
    }

    public ConfigApplicationService(AppConfigRepository repository, Supplier<StorageSettings> storageDefaults,
                                    WorkerPoolManager workerPool, IntSupplier workerParallelismDefaults,
                                    ConfigChangePublisher publisher) {
        this.repository = repository;
        this.storageDefaults = storageDefaults;
        this.workerPool = workerPool;
        this.publisher = publisher;
        AppConfig loaded = repository.load();
        if (loaded == null) {
            // yml 仅用于首次初始化：已有配置一律以共享库为准，避免多实例启动时 revision 互相冲突
            loaded = new AppConfig();
            applyStorageDefaults(loaded.getStorage(), storageDefaults.get());
            loaded.getCluster().setWorkerParallelism(Math.max(1, workerParallelismDefaults.getAsInt()));
            repository.save(loaded, 0);
        }
        this.cache.set(loaded);
        workerPool.resize(loaded.getCluster().getWorkerParallelism());
    }

    private static boolean applyStorageDefaults(StorageSettings target, StorageSettings defaults) {
        boolean changed = false;
        if (!Objects.equals(target.getEndpoint(), defaults.getEndpoint())) {
            target.setEndpoint(defaults.getEndpoint()); changed = true;
        }
        if (!Objects.equals(target.getRegion(), defaults.getRegion())) {
            target.setRegion(defaults.getRegion()); changed = true;
        }
        if (!Objects.equals(target.getBucket(), defaults.getBucket())) {
            target.setBucket(defaults.getBucket()); changed = true;
        }
        if (!Objects.equals(target.getAccessKey(), defaults.getAccessKey())) {
            target.setAccessKey(defaults.getAccessKey()); changed = true;
        }
        if (!Objects.equals(target.getSecretKey(), defaults.getSecretKey())) {
            target.setSecretKey(defaults.getSecretKey()); changed = true;
        }
        if (target.isPathStyleAccess() != defaults.isPathStyleAccess()) {
            target.setPathStyleAccess(defaults.isPathStyleAccess()); changed = true;
        }
        if (!Objects.equals(target.getPublicBaseUrl(), defaults.getPublicBaseUrl())) {
            target.setPublicBaseUrl(defaults.getPublicBaseUrl()); changed = true;
        }
        if (target.getDownloadMode() != defaults.getDownloadMode()) {
            target.setDownloadMode(defaults.getDownloadMode()); changed = true;
        }
        if (target.getPresignExpirySeconds() != defaults.getPresignExpirySeconds()) {
            target.setPresignExpirySeconds(defaults.getPresignExpirySeconds()); changed = true;
        }
        if (target.isAutoCreateBucket() != defaults.isAutoCreateBucket()) {
            target.setAutoCreateBucket(defaults.isAutoCreateBucket()); changed = true;
        }
        return changed;
    }

    public AppConfig current() {
        return cache.get();
    }

    /**
     * 从共享库刷新本节点配置。广播丢失、节点晚于广播加入集群时的兜底；
     * revision 单调比较，重复或乱序通知天然幂等。
     */
    public synchronized void refreshIfChanged() {
        int dbRevision = repository.currentRevision();
        if (dbRevision <= cache.get().getRevision()) return;
        AppConfig reloaded = repository.load();
        if (reloaded == null || reloaded.getRevision() <= cache.get().getRevision()) return;
        cache.set(reloaded);
        workerPool.resize(reloaded.getCluster().getWorkerParallelism());
        log.info("配置已从集群刷新 revision={} workerParallelism={}",
                reloaded.getRevision(), reloaded.getCluster().getWorkerParallelism());
    }

    /** 全量保存；section 校验已由调用方完成，这里做整体合法性校验。 */
    public AppConfig save(AppConfig config) {
        config.validateAll();
        int revision = repository.save(config, config.getRevision());
        config.setRevision(revision);
        cache.set(config);
        workerPool.resize(config.getCluster().getWorkerParallelism());
        publisher.publish(revision);
        return config;
    }

    /** 提供给 S3/回调适配器的快照引用。 */
    public AppConfig snapshot() {
        return cache.get();
    }
}
