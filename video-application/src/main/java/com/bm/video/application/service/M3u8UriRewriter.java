package com.bm.video.application.service;

import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.OutputArtifact;
import com.bm.video.domain.model.job.PathMode;
import com.bm.video.domain.model.job.Rendition;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;

/** m3u8 URI 重写：相对路径保持原名，绝对路径拼上 baseUrl；同时生成 master playlist。 */
public final class M3u8UriRewriter {

    private M3u8UriRewriter() {}

    /**
     * ABSOLUTE 模式把分片 / 密钥 URI 换成对象存储的可访问地址（预签名或公网域名），
     * 这样 m3u8 本身是通用的，不依赖生成它的这个服务。
     *
     * @param urlResolver 对象键 → 可访问 URL，通常传 ObjectStorage::downloadUrl
     */
    public static byte[] rewrite(byte[] playlistContent, HlsOptions options, String objectPrefix,
                                 Function<String, String> urlResolver) {
        if (options.pathMode() != PathMode.ABSOLUTE) {
            return playlistContent;
        }
        Function<String, String> effective = effectiveResolver(options, urlResolver);
        StringBuilder result = new StringBuilder();
        for (String line : new String(playlistContent, StandardCharsets.UTF_8).split("\\R", -1)) {
            String rewritten = line;
            if (!line.isBlank() && !line.startsWith("#")) {
                rewritten = resolveUri(line.trim(), objectPrefix, effective);
            } else if (line.startsWith("#EXT-X-KEY") && line.contains("URI=\"")) {
                rewritten = rewriteAttribute(line, "URI", objectPrefix, effective);
            }
            result.append(rewritten).append('\n');
        }
        return result.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String resolveUri(String value, String objectPrefix, Function<String, String> urlResolver) {
        if (value.startsWith("http://") || value.startsWith("https://")) return value;
        String name = fileName(value);
        return urlResolver.apply(trimSlash(objectPrefix) + "/" + name);
    }

    private static String rewriteAttribute(String line, String attr, String objectPrefix,
                                           Function<String, String> urlResolver) {
        String marker = attr + "=\"";
        int start = line.indexOf(marker);
        if (start < 0) return line;
        start += marker.length();
        int end = line.indexOf('"', start);
        if (end < 0) return line;
        String value = line.substring(start, end);
        if (value.startsWith("http://") || value.startsWith("https://")) return line;
        String resolved = resolveUri(value, objectPrefix, urlResolver);
        return line.substring(0, start) + resolved + line.substring(end);
    }

    private static String fileName(String value) {
        if (value.startsWith("/") || value.contains(":\\")) {
            return value.substring(value.lastIndexOf('/') + 1);
        }
        return value;
    }

    private static Function<String, String> effectiveResolver(HlsOptions options,
                                                              Function<String, String> fallback) {
        String base = options.normalizedBaseUrl();
        return base.isEmpty() ? fallback : key -> base + "/" + key;
    }

    private static String trimSlash(String value) {
        return value == null || value.isBlank() ? "" : value.replaceAll("/+$", "");
    }

    /** 生成主播放列表；BANDWIDTH 用码率或经验值估算。 */
    public static byte[] masterPlaylist(HlsOptions options, List<OutputArtifact> outputs, List<Rendition> renditions,
                                        Function<String, String> urlResolver) {
        Function<String, String> effective = effectiveResolver(options, urlResolver);
        StringBuilder sb = new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n");
        for (OutputArtifact out : outputs) {
            Rendition r = renditions.stream().filter(x -> x.id().equals(out.renditionId())).findFirst().orElse(null);
            if (r == null) continue;
            long bandwidth = r.bitrateKbps() != null ? r.bitrateKbps() * 1000L : estimateBandwidth(r);
            sb.append("#EXT-X-STREAM-INF:BANDWIDTH=").append(bandwidth)
                    .append(",RESOLUTION=").append(r.resolution())
                    .append(",CODECS=\"").append(codecs(r)).append("\"\n");
            String uri = options.pathMode() == PathMode.ABSOLUTE
                    ? effective.apply(trimSlash(out.objectPrefix()) + "/index.m3u8")
                    : out.renditionId() + "/index.m3u8";
            sb.append(uri).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static long estimateBandwidth(Rendition r) {
        long pixels = (long) r.resolution().width() * r.resolution().height();
        return switch (r.codec()) {
            case H264 -> Math.max(500_000L, pixels * 2);
            case H265 -> Math.max(400_000L, pixels);
            case AV1 -> Math.max(300_000L, pixels * 3 / 4);
        };
    }

    private static String codecs(Rendition r) {
        return switch (r.codec()) {
            case H264 -> "avc1.640028";
            case H265 -> "hvc1.1.6.L93.B0";
            case AV1 -> "av01.0.05M.08";
        };
    }
}
