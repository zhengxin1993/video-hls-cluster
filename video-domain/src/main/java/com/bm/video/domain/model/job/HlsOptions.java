package com.bm.video.domain.model.job;

import io.swagger.v3.oas.annotations.media.Schema;

/** HLS 输出参数，配置界面保存的正是这个对象。 */
@Schema(description = "HLS/m3u8 输出参数：分片时长、路径模式、分片格式与加密选项")
public record HlsOptions(
        @Schema(description = "每个 TS 分片的时长（秒），范围 (0,60]", example = "6") double segmentSeconds,
        @Schema(description = "m3u8 中保留的分片数；0 表示 VOD 全量列表", example = "0") int playlistSize,
        @Schema(description = "分片 URI 路径模式：RELATIVE 相对 / ABSOLUTE 绝对") PathMode pathMode,
        @Schema(description = "ABSOLUTE 模式下的 CDN/对象存储基础地址；RELATIVE 可为空",
                example = "http://127.0.0.1:9000/video-hls") String baseUrl,
        @Schema(description = "分片封装格式：ts 或 m4s", example = "ts") String segmentFormat,
        @Schema(description = "是否生成 master m3u8 聚合清单") boolean masterPlaylist,
        @Schema(description = "是否启用 AES-128 加密") boolean aes128,
        @Schema(description = "AES-128 密钥 URI；aes128=true 时必填") String keyUri) {

    public HlsOptions {
        if (segmentSeconds <= 0 || segmentSeconds > 60) {
            throw new IllegalArgumentException("segmentSeconds must be in (0, 60]");
        }
        playlistSize = Math.max(0, playlistSize);
        pathMode = pathMode == null ? PathMode.RELATIVE : pathMode;
        segmentFormat = (segmentFormat == null || segmentFormat.isBlank()) ? "ts" : segmentFormat;
        if (!"ts".equals(segmentFormat) && !"m4s".equals(segmentFormat)) {
            throw new IllegalArgumentException("segmentFormat must be ts or m4s");
        }
    }

    public static HlsOptions defaults() {
        return new HlsOptions(6.0, 0, PathMode.RELATIVE, null, "ts", true, false, null);
    }

    public String normalizedBaseUrl() {
        return baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
    }

    /** 强制按 ABSOLUTE + 运行时 URL 解析器重写分片 URI（用于预签名/公开直连模式）。 */
    public HlsOptions forcedAbsolute() {
        return new HlsOptions(segmentSeconds, playlistSize, PathMode.ABSOLUTE, null,
                segmentFormat, masterPlaylist, aes128, keyUri);
    }

    /** 强制保留 RELATIVE 分片 URI（由播放代理在返回时即时重写为直连地址）。 */
    public HlsOptions forcedRelative() {
        return new HlsOptions(segmentSeconds, playlistSize, PathMode.RELATIVE, null,
                segmentFormat, masterPlaylist, aes128, keyUri);
    }
}
