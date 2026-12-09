package com.bm.video.application.service.internal;

import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.SliceTask;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 单个清晰度档位切片并上传的内部结果。
 *
 * <p>由 {@code JobExecutionService} 在并发执行时收集；不属于 API 契约，
 * 但同样以独立 record 文件承载，便于统一添加文档备注。</p>
 */
@Schema(description = "内部执行结果：一个清晰度档位的切片/上传 outcome（不对外暴露）")
public record RenditionOutcome(
        @Schema(description = "对应的清晰度档位") Rendition rendition,
        @Schema(description = "对应的切片任务") SliceTask task,
        @Schema(description = "生成的切片文件数量") int segmentCount,
        @Schema(description = "失败原因；成功时为 null") String error) {
}
