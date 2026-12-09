package com.bm.video.application.port.cluster;

import io.swagger.v3.oas.annotations.media.Schema;

/** 注册中心发现的实例地址。 */
@Schema(description = "从注册中心发现的单个实例地址")
public record PeerView(
        @Schema(description = "主机地址", example = "127.0.0.1") String host,
        @Schema(description = "advertise 端口（HTTP 端口）", example = "8080") Integer port) {
}
