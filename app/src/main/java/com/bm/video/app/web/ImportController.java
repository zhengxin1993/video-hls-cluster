package com.bm.video.app.web;

import com.bm.video.app.web.dto.ImportRequest;
import com.bm.video.application.dto.ImportAccepted;
import com.bm.video.application.port.JobExecutionResult;
import com.bm.video.application.service.ImportApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.CompletionStage;

@RestController
@RequestMapping("/api/videos")
@Tag(name = "Import", description = "视频导入：同步等待 / 异步回调")
public class ImportController {

    private final ImportApplicationService imports;

    public ImportController(ImportApplicationService imports) {
        this.imports = imports;
    }

    @PostMapping("/import")
    @Operation(summary = "同步导入",
            description = "等待切片完成，直接返回 success 标记与不同清晰度的 m3u8 下载地址列表")
    public CompletionStage<JobExecutionResult> importSync(@RequestBody ImportRequest request) {
        return imports.importSync(request.toCommand(false));
    }

    @PostMapping("/import/async")
    @Operation(summary = "异步导入",
            description = "立即返回 jobId；完成后 POST 回调地址，body 结构与同步接口返回一致")
    public CompletionStage<ImportAccepted> importAsync(@RequestBody ImportRequest request) {
        return imports.importAsync(request.toCommand(true));
    }
}
