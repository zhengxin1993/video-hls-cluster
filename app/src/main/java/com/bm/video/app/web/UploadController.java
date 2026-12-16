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
@Tag(name = "Upload", description = "预签名直传 RustFS：init 返回每片 presigned URL，前端直传后 complete")
public class UploadController {

    private final UploadApplicationService uploads;

    public UploadController(UploadApplicationService uploads) {
        this.uploads = uploads;
    }

    @PostMapping("/init")
    @Operation(summary = "初始化/恢复上传会话并下发预签名地址",
            description = "相同 fileHash + fileSize 会恢复未完成会话；tickets 给出每个缺失分片的预签名 URL，前端直传 RustFS")
    public UploadInitResult init(@RequestBody UploadInitCommand command) {
        return uploads.init(command);
    }

    @Deprecated
    @PostMapping(value = "/{uploadId}/chunks/{index}", consumes = "multipart/form-data")
    @Operation(summary = "（兼容旧客户端）经后端上传单个分片",
            description = "新客户端应使用 init 返回的预签名 URL 直传 RustFS；此端点保留仅为兼容")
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
