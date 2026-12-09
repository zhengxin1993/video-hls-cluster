package com.bm.video.app.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 单个清晰度档位。 */
@Schema(description = "单个清晰度档位：分辨率 + 编码 + 可选帧率/码率")
public record RenditionDto(
        @Schema(description = "档位标识，输出目录与回调中回传", example = "r720") String id,
        @Schema(description = "输出宽度（像素）", example = "1280") int width,
        @Schema(description = "输出高度（像素）", example = "720") int height,
        @Schema(description = "编码格式：h264 / h265 / av1，默认 h264", example = "h265") String codec,
        @Schema(description = "帧率，留空沿用源视频", example = "30") Integer fps,
        @Schema(description = "视频码率(kbps)，留空使用 CRF", example = "2500") Integer bitrateKbps) {
}
