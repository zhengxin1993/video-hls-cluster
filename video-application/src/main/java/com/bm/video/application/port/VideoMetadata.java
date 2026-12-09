package com.bm.video.application.port;

import com.bm.video.domain.model.job.Resolution;
import io.swagger.v3.oas.annotations.media.Schema;

/** 通过 ByteDeco FFmpeg 探测到的源视频元信息。 */
@Schema(description = "ByteDeco FFmpeg 探测出的源视频元信息（内部使用）")
public record VideoMetadata(
        @Schema(description = "源视频分辨率") Resolution resolution,
        @Schema(description = "帧率", example = "25.0") double frameRate,
        @Schema(description = "时长（微秒）", example = "30000000") long durationMicros,
        @Schema(description = "视频编码名称", example = "h264") String videoCodec,
        @Schema(description = "音频编码名称；无音轨时为 null", example = "aac") String audioCodec,
        @Schema(description = "容器格式", example = "mov,mp4,m4a,3gp,3g2,mj2") String container) {
}
