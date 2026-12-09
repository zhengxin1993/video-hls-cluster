package com.bm.video.app.web;

import com.bm.video.application.dto.*;
import com.bm.video.application.service.UploadApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/uploads")
@Tag(name = "Upload", description = "分片断点续传：init → chunks → complete")
public class UploadController {

    private final UploadApplicationService uploads;

    public UploadController(UploadApplicationService uploads) {
        this.uploads = uploads;
    }

    @PostMapping("/init")
    @Operation(summary = "初始化/恢复上传会话",
            description = "相同 fileHash + fileSize 会恢复未完成会话，返回已上传分片序号，前端只补缺失分片")
    public UploadInitResult init(@RequestBody UploadInitCommand command) {
        return uploads.init(command);
    }

    @PostMapping(value = "/{uploadId}/chunks/{index}", consumes = "multipart/form-data")
    @Operation(summary = "上传单个分片", description = "相同 index + checksum 重复提交幂等返回原 ETag")
    public ChunkUploadResult chunk(@PathVariable String uploadId,
                                   @PathVariable int index,
                                   @RequestParam("chunk") MultipartFile chunk,
                                   @RequestParam(required = false) String checksum) {
        try {
            return uploads.uploadChunk(uploadId, index, chunk.getBytes(), checksum);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取分片失败", e);
        }
    }

    @PostMapping("/{uploadId}/complete")
    @Operation(summary = "合并分片并返回 assetId", description = "assetId 用于后续的视频导入接口")
    public UploadCompleteResult complete(@PathVariable String uploadId) {
        return uploads.complete(uploadId);
    }

    @GetMapping("/{uploadId}")
    @Operation(summary = "查询上传进度")
    public UploadStatusResult status(@PathVariable String uploadId) {
        return uploads.status(uploadId);
    }

    @DeleteMapping("/{uploadId}")
    @Operation(summary = "撤销上传会话", description = "同时中止对象存储的 multipart upload")
    public Map<String, String> abort(@PathVariable String uploadId) {
        uploads.abort(uploadId);
        return Map.of("uploadId", uploadId, "status", "ABORTED");
    }
}
