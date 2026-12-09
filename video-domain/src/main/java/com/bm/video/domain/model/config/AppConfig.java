package com.bm.video.domain.model.config;

/**
 * 运行时配置聚合根。存 SQLite 的 app_config 表，配置界面保存后立即生效；
 * 集群发现/端口等启动参数仍在 yml，worker 线程数由 cluster 段热更新。
 */
public final class AppConfig {

    private String name = "default";
    private int revision = 1;
    private StorageSettings storage = new StorageSettings();
    private UploadPolicy upload = new UploadPolicy();
    private TranscodeSettings transcode = new TranscodeSettings();
    private CallbackPolicy callback = new CallbackPolicy();
    private HlsProfile hlsProfile = new HlsProfile();
    private ShardingSettings sharding = new ShardingSettings();
    private ClusterSettings cluster = new ClusterSettings();

    public void validateAll() {
        storage.validate();
        upload.validate();
        transcode.validate();
        callback.validate();
        hlsProfile.validate();
        sharding.validate();
        cluster.validate();
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getRevision() { return revision; }
    public void setRevision(int revision) { this.revision = revision; }
    public StorageSettings getStorage() { return storage; }
    public void setStorage(StorageSettings storage) { this.storage = storage == null ? new StorageSettings() : storage; }
    public UploadPolicy getUpload() { return upload; }
    public void setUpload(UploadPolicy upload) { this.upload = upload == null ? new UploadPolicy() : upload; }
    public TranscodeSettings getTranscode() { return transcode; }
    public void setTranscode(TranscodeSettings transcode) { this.transcode = transcode == null ? new TranscodeSettings() : transcode; }
    public CallbackPolicy getCallback() { return callback; }
    public void setCallback(CallbackPolicy callback) { this.callback = callback == null ? new CallbackPolicy() : callback; }
    public HlsProfile getHlsProfile() { return hlsProfile; }
    public void setHlsProfile(HlsProfile hlsProfile) { this.hlsProfile = hlsProfile == null ? new HlsProfile() : hlsProfile; }
    public ShardingSettings getSharding() { return sharding; }
    public void setSharding(ShardingSettings sharding) { this.sharding = sharding == null ? new ShardingSettings() : sharding; }
    public ClusterSettings getCluster() { return cluster; }
    public void setCluster(ClusterSettings cluster) { this.cluster = cluster == null ? new ClusterSettings() : cluster; }
}
