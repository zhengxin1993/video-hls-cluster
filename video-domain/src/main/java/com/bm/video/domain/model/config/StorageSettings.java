package com.bm.video.domain.model.config;

/** 对象存储连接参数；默认指向本地 RustFS（S3 兼容）。 */
public final class StorageSettings {

    private String endpoint = "http://127.0.0.1:9000";
    private String region = "us-east-1";
    private String bucket = "video-hls";
    private String accessKey = "rustfs";
    private String secretKey = "rustfs12345";
    private boolean pathStyleAccess = true;
    /** 对外 RustFS 地址，预签名 URL 用它取 scheme://host:port；留空则用 endpoint。 */
    private String publicBaseUrl = "";
    /** HLS 播放/下载直连模式，默认仍走 JVM 代理。 */
    private DownloadMode downloadMode = DownloadMode.PROXY;
    private int presignExpirySeconds = 3600;
    private boolean autoCreateBucket = true;

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getBucket() { return bucket; }
    public void setBucket(String bucket) { this.bucket = bucket; }
    public String getAccessKey() { return accessKey; }
    public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
    public String getSecretKey() { return secretKey; }
    public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
    public boolean isPathStyleAccess() { return pathStyleAccess; }
    public void setPathStyleAccess(boolean pathStyleAccess) { this.pathStyleAccess = pathStyleAccess; }
    public String getPublicBaseUrl() { return publicBaseUrl; }
    public void setPublicBaseUrl(String publicBaseUrl) { this.publicBaseUrl = publicBaseUrl; }
    public DownloadMode getDownloadMode() { return downloadMode == null ? DownloadMode.PROXY : downloadMode; }
    public void setDownloadMode(DownloadMode downloadMode) { this.downloadMode = downloadMode; }
    public int getPresignExpirySeconds() { return presignExpirySeconds; }
    public void setPresignExpirySeconds(int presignExpirySeconds) { this.presignExpirySeconds = presignExpirySeconds; }
    public boolean isAutoCreateBucket() { return autoCreateBucket; }
    public void setAutoCreateBucket(boolean autoCreateBucket) { this.autoCreateBucket = autoCreateBucket; }

    /** 检测配置合法性，界面保存时直接调用。 */
    public void validate() {
        if (endpoint == null || endpoint.isBlank()) throw new IllegalArgumentException("endpoint 不能为空");
        if (bucket == null || bucket.isBlank()) throw new IllegalArgumentException("bucket 不能为空");
        if (accessKey == null || accessKey.isBlank() || secretKey == null || secretKey.isBlank()) {
            throw new IllegalArgumentException("accessKey / secretKey 不能为空");
        }
        if (presignExpirySeconds < 60 || presignExpirySeconds > 86400 * 7) {
            throw new IllegalArgumentException("presignExpirySeconds 需在 60 ~ 604800 之间");
        }
    }
}
