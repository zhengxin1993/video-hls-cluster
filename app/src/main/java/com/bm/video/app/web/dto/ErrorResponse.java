package com.bm.video.app.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 统一错误响应。 */
@Schema(description = "统一错误响应：error 为类别，detail 为具体原因")
public record ErrorResponse(
        @Schema(description = "错误类别，如 参数不合法 / 状态冲突 / 服务内部错误",
                example = "参数不合法") String error,
        @Schema(description = "错误详情，来自异常消息") String detail) {
}
