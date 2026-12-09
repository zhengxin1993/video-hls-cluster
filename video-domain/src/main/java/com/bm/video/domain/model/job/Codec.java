package com.bm.video.domain.model.job;

/** 输出视频编码。ffmpeg 编码器映射放在基础设施层，领域层只保留业务语义。 */
public enum Codec {
    H264,
    H265,
    AV1;

    public static Codec parse(String value) {
        if (value == null || value.isBlank()) {
            return H264;
        }
        return switch (value.trim().replace('-', '_').toUpperCase()) {
            case "H264", "AVC", "LIBX264" -> H264;
            case "H265", "HEVC", "LIBX265" -> H265;
            case "AV1", "LIBAOM_AV1", "LIBSVTAV1" -> AV1;
            default -> throw new IllegalArgumentException("unsupported codec: " + value);
        };
    }
}
