package com.bm.video.app.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 回调测试请求。 */
@Schema(description = "回调测试请求：向指定 URL 发送一条 jobId=ping 的示例回调")
public record CallbackTestRequest(
        @Schema(description = "接收回调的 URL", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "https://example.com/hooks/video") String url,
        @Schema(description = "HMAC-SHA256 签名密钥；留空使用配置界面默认值") String secret) {
}
