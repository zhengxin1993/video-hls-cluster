package com.bm.video.domain.model.job;

import io.swagger.v3.oas.annotations.media.Schema;

/** 一个清晰度档位产出的 m3u8 下载地址列表项。 */
@Schema(description = "单个清晰度档位的最终产物：m3u8 地址与分片数量")
public record OutputArtifact(
        @Schema(description = "档位标识，与请求中的 rendition.id 对应", example = "r720") String renditionId,
        @Schema(description = "实际输出分辨率") Resolution resolution,
        @Schema(description = "实际编码格式", example = "h264") Codec codec,
        @Schema(description = "该档位的 m3u8 下载地址") String m3u8Url,
        @Schema(description = "master m3u8 地址；未开启聚合清单时为 null") String masterM3u8Url,
        @Schema(description = "生成的视频分片个数", example = "12") int segmentCount,
        @Schema(description = "对象存储中的输出目录前缀") String objectPrefix) {
}
