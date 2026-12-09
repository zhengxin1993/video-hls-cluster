package com.bm.video.domain.model.job;

import io.swagger.v3.oas.annotations.media.Schema;

/** 一个输出清晰度档位：分辨率 + 编码 + 可选码率/帧率。 */
@Schema(description = "输出清晰度档位：分辨率 + 编码 + 可选帧率/码率")
public record Rendition(
        @Schema(description = "档位标识，输出目录与回调中回传", example = "r720") String id,
        @Schema(description = "输出分辨率（宽 x 高）") Resolution resolution,
        @Schema(description = "视频编码：H264 / H265 / AV1", example = "H264") Codec codec,
        @Schema(description = "帧率；null 表示沿用源视频", example = "30") Integer fps,
        @Schema(description = "视频码率(kbps)；null 表示使用 CRF", example = "2500") Integer bitrateKbps) {

    public Rendition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("rendition id is required");
        }
        if (resolution == null) {
            throw new IllegalArgumentException("resolution is required");
        }
        codec = codec == null ? Codec.H264 : codec;
    }

    public static Rendition of(String id, int width, int height, Codec codec) {
        return new Rendition(id, new Resolution(width, height), codec, null, null);
    }

    /** 同一任务内用于去重的业务键。 */
    public String key() {
        return resolution + "-" + codec.name();
    }
}
