package com.bm.video.app.config.discovery;

import io.swagger.v3.oas.annotations.media.Schema;

/** 静态发现用的服务实例地址（yml 中 app.cluster.discovery.static-services）。 */
@Schema(description = "静态服务发现配置中的单个实例地址")
public record Endpoint(
        @Schema(description = "实例主机地址", example = "127.0.0.1") String host,
        @Schema(description = "实例 advertise 端口", example = "8080") int port) {
}
