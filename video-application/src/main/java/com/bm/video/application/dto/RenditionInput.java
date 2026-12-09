package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 应用层清晰度档位输入。 */
@Schema(description = "清晰度档位输入（应用层防腐层，Web DTO 转换后使用）")
public record RenditionInput(
        @Schema(description = "档位标识", example = "r720") String id,
        @Schema(description = "输出宽度；留空按源视频等比缩放", example = "1280") Integer width,
        @Schema(description = "输出高度；留空按源视频等比缩放", example = "720") Integer height,
        @Schema(description = "编码：h264 / h265 / av1", example = "h264") String codec,
        @Schema(description = "帧率；留空沿用源视频", example = "30") Integer fps,
        @Schema(description = "视频码率(kbps)；留空使用 CRF", example = "2500") Integer bitrateKbps) {
}
