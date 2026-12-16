package com.bm.video.domain.model.config;

/** HLS 播放/下载链路的直连模式：决定 m3u8 与分片是否经过 JVM 代理、是否带临时签名。 */
public enum DownloadMode {
    /** 全部经 JVM 代理（旧行为）：m3u8 与分片都从 /api/hls 读取，客户端不接触对象存储。 */
    PROXY,
    /** 分片直连 + m3u8 留代理：代理返回 m3u8 时把分片 URI 动态改成预签名直连地址，签名不过期。 */
    PRESIGNED_SEGMENTS,
    /** m3u8 与分片全部预签名直连：完全不经过 JVM，但签名有有效期，过期需重新生成 m3u8。 */
    PRESIGNED_ALL,
    /** 公开桶直连：全部使用 publicBaseUrl 普通地址，不经过 JVM、无签名过期，但要求桶公开可读。 */
    PUBLIC
}
