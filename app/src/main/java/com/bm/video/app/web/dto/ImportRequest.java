package com.bm.video.app.web.dto;

import com.bm.video.application.dto.ImportCommand;
import com.bm.video.application.dto.RenditionInput;
import com.bm.video.domain.model.job.HlsOptions;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 视频导入请求（同步与异步共用；异步需额外提供 callbackUrl）。 */
@Schema(description = "视频导入请求（同步与异步共用；异步导入必须提供 callbackUrl）")
public record ImportRequest(
        @Schema(description = "上传完成后返回的 assetId；优先以此为准，留空时使用 jobId",
                example = "demo-video-001") String assetId,
        @Schema(description = "不同分辨率/编码的输出档位列表；留空则按源分辨率生成 H.264") List<RenditionDto> renditions,
        @Schema(description = "HLS/m3u8 参数；留空使用配置界面的默认模板") HlsOptions hls,
        @Schema(description = "异步导入的回调地址；必须有 https（配置界面可放开）",
                example = "https://example.com/hooks/video") String callbackUrl,
        @Schema(description = "回调签名密钥；留空使用配置界面默认值") String callbackSecret,
        @Schema(description = "兼容字段：留空则等于 assetId；与 assetId 不一致时被忽略，以 assetId 为准",
                example = "demo-video-001") String jobId) {

    public ImportCommand toCommand(boolean async) {
        List<RenditionInput> inputs = renditions == null ? List.of() : renditions.stream()
                .map(r -> new RenditionInput(r.id(), r.width(), r.height(), r.codec(), r.fps(), r.bitrateKbps()))
                .toList();
        return new ImportCommand(assetId, inputs, hls, async, callbackUrl, callbackSecret, jobId);
    }
}
