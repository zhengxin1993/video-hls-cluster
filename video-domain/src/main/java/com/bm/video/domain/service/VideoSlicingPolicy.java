package com.bm.video.domain.service;

import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.Resolution;
import com.bm.video.domain.model.job.TranscodeJob;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 切片领域的纯策略：输出键规划、档位规范化、幂等判定。不依赖任何外部技术。 */
public final class VideoSlicingPolicy {

    private VideoSlicingPolicy() {}

    public static String outputPrefix(String jobId, String renditionId) {
        return "hls/jobs/" + safe(jobId) + "/" + safe(renditionId);
    }

    public static String playlistKey(String objectPrefix) {
        return objectPrefix + "/index.m3u8";
    }

    public static String masterKey(String jobId) {
        return "hls/jobs/" + safe(jobId) + "/master.m3u8";
    }

    public static String segmentKey(String objectPrefix, int index, String format) {
        return String.format(objectPrefix + "/seg-%05d." + format, index);
    }

    /**
     * 规范化清晰度列表：跳过超过源分辨率的档位、宽高取偶、按业务键去重、限制数量。
     * 顺序保持不变，界面展示与回调顺序一致。
     */
    public static List<Rendition> normalize(List<Rendition> requested, Resolution source, int maxRenditions) {
        if (requested == null || requested.isEmpty()) {
            // 未指定时按源分辨率生成一个 H.264 档位
            return List.of(Rendition.of("auto", source.width() - source.width() % 2,
                    source.height() - source.height() % 2,
                    com.bm.video.domain.model.job.Codec.H264));
        }
        Set<String> seen = new LinkedHashSet<>();
        List<Rendition> result = new ArrayList<>();
        for (Rendition r : requested) {
            Resolution even = r.resolution().even();
            // 720p 这类档位按“短边”理解：源为竖屏而请求写横屏时自动交换宽高，保持比例不拉伸
            if (source != null && source.width() > 0 && source.height() > 0) {
                boolean sourcePortrait = source.height() > source.width();
                boolean requestedPortrait = even.height() > even.width();
                if (sourcePortrait != requestedPortrait) {
                    even = new Resolution(even.height(), even.width());
                }
            }
            if (even.width() < 2 || even.height() < 2) continue;
            if (source != null && even.largerThan(source)) continue;
            Rendition normalized = new Rendition(r.id(), even, r.codec(), r.fps(), r.bitrateKbps());
            if (seen.add(normalized.key())) result.add(normalized);
            if (result.size() >= maxRenditions) break;
        }
        if (result.isEmpty()) {
            Resolution even = source == null ? new Resolution(1280, 720) : source.even();
            result.add(Rendition.of("auto", Math.max(2, even.width()), Math.max(2, even.height()),
                    com.bm.video.domain.model.job.Codec.H264));
        }
        return List.copyOf(result);
    }

    /** 任务是否还需要真正切片：全部档位都已有产物时直接复用，避免重复切。 */
    public static boolean needsSlicing(TranscodeJob job) {
        return !job.allRenditionsCompleted();
    }

    private static String safe(String value) {
        return value == null ? "unknown" : value.replaceAll("[^A-Za-z0-9_.-]", "_");
    }
}
