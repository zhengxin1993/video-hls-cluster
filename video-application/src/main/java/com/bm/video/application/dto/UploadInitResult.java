package com.bm.video.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 上传会话初始化结果，含已上传分片索引。 */
@Schema(description = "上传会话初始化结果，uploadedChunks 告诉客户端哪些分片可跳过")
public record UploadInitResult(
        @Schema(description = "上传会话 ID，后续分片上传使用", example = "up-8b6f5d5e") String uploadId,
        @Schema(description = "服务端最终采用的分片大小（字节）", example = "8388608") int chunkSize,
        @Schema(description = "总分片数", example = "2") int totalChunks,
        @Schema(description = "对象存储中已存在的分片序号列表（从 0 开始）") List<Integer> uploadedChunks,
        @Schema(description = "是否复用了历史会话") boolean resumed) {
}
