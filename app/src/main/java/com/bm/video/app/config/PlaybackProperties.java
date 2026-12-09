package com.bm.video.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 对外播放地址前缀：m3u8/分片由本应用代理，客户端不会拿到对象存储的签名参数。 */
@ConfigurationProperties(prefix = "app.playback")
public final class PlaybackProperties {

    private String baseUrl = "http://127.0.0.1:8080";

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String normalizedBaseUrl() {
        return baseUrl == null || baseUrl.isBlank() ? "" : baseUrl.replaceAll("/+$", "");
    }
}
