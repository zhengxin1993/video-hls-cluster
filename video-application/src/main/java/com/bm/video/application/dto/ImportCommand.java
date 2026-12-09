package com.bm.video.application.dto;

import com.bm.video.domain.model.job.HlsOptions;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 视频导入用例命令。 */
@Schema(description = "视频导入用例命令：同步/异步由 async 标记，异步需提供 callbackUrl")
public record ImportCommand(
        @Schema(description = "已上传视频资产的 assetId") String assetId,
        @Schema(description = "分辨率/编码档位列表") List<RenditionInput> renditions,
        @Schema(description = "HLS/m3u8 参数，null 时使用运行时默认模板") HlsOptions hls,
        @Schema(description = "是否异步执行；异步时立即返回 jobId") boolean async,
        @Schema(description = "异步完成后的回调地址") String callbackUrl,
        @Schema(description = "回调签名密钥") String callbackSecret,
        @Schema(description = "任务 ID，可自定义；留空则使用 assetId，传入时必须与 assetId 一致") String jobId) {
}
