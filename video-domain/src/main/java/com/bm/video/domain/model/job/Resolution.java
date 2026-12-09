package com.bm.video.domain.model.job;

import io.swagger.v3.oas.annotations.media.Schema;

/** 分辨率值对象。 */
@Schema(description = "视频分辨率值对象（宽 x 高，均为正整数）")
public record Resolution(
        @Schema(description = "宽度（像素）", example = "1280") int width,
        @Schema(description = "高度（像素）", example = "720") int height) {

    public Resolution {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("resolution must be positive: " + width + "x" + height);
        }
    }

    /** H.264/H.265 要求宽高为偶数，向上/向下取偶由领域策略统一处理。 */
    public Resolution even() {
        return new Resolution(width - (width % 2), height - (height % 2));
    }

    public boolean largerThan(Resolution other) {
        return width > other.width || height > other.height;
    }

    @Override
    public String toString() {
        return width + "x" + height;
    }
}
