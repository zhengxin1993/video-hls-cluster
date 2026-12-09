package com.bm.video.domain.model.upload;

/** 上传会话状态。 */
public enum UploadStatus {
    INITIATED,
    UPLOADING,
    COMPLETED,
    ABORTED,
    FAILED
}
