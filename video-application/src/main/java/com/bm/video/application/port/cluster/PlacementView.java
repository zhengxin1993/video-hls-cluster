package com.bm.video.application.port.cluster;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/** 视频归属与分布预览。 */
@Schema(description = "一致性哈希分布预览：videoId 归属节点及样例 key 分布统计")
public record PlacementView(
        @Schema(description = "待查询的视频 ID", example = "abc123") String videoId,
        @Schema(description = "该视频应当归属的节点地址") String owner,
        @Schema(description = "样例 key 到节点的分布计数") Map<String, Integer> distribution) {
}
