package com.bm.video.domain.repository;

import com.bm.video.domain.model.upload.UploadSession;

import java.util.List;
import java.util.Optional;

public interface UploadSessionRepository {

    void save(UploadSession session);

    Optional<UploadSession> findById(String uploadId);

    /** 用文件指纹找未完成的会话，支持「同一文件秒传 / 续传」。 */
    Optional<UploadSession> findResumableByHash(String fileHash, long fileSize);

    List<UploadSession> findExpiredSessions(java.time.Instant before);

    void delete(String uploadId);
}
