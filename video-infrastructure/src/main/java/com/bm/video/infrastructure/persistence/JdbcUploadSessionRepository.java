package com.bm.video.infrastructure.persistence;

import com.bm.video.domain.model.upload.UploadPart;
import com.bm.video.domain.model.upload.UploadSession;
import com.bm.video.domain.model.upload.UploadStatus;
import com.bm.video.domain.repository.UploadSessionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** JDBC 上传会话仓储（SQLite/MySQL 通用）；分片进度与会话同事务写入，避免状态错位。 */
public final class JdbcUploadSessionRepository implements UploadSessionRepository {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final SqlDialect dialect;

    public JdbcUploadSessionRepository(JdbcTemplate jdbc, TransactionTemplate tx, SqlDialect dialect) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.dialect = dialect;
    }

    @Override
    public void save(UploadSession session) {
        tx.executeWithoutResult(status -> {
            jdbc.update(dialect.upsert("""
                            INSERT INTO upload_session(upload_id, file_name, file_size, content_type, file_hash,
                                chunk_size, total_chunks, status, storage_upload_id, asset_id, created_at, updated_at)
                            VALUES(?,?,?,?,?,?,?,?,?,?,?,?)""",
                            "upload_id", "status", "storage_upload_id", "asset_id", "updated_at"),
                    session.uploadId(), session.fileName(), session.fileSize(), session.contentType(),
                    session.fileHash(), session.chunkSize(), session.totalChunks(), session.status().name(),
                    session.storageUploadId(), session.assetId(),
                    Timestamp.from(session.createdAt()), Timestamp.from(session.updatedAt()));
            for (UploadPart part : session.parts().values()) {
                jdbc.update(dialect.upsert("""
                                INSERT INTO upload_part(upload_id, part_index, etag, size, checksum, uploaded_at)
                                VALUES(?,?,?,?,?,?)""",
                                "upload_id, part_index", "etag", "size", "checksum", "uploaded_at"),
                        session.uploadId(), part.index(), part.etag(), part.size(), part.checksum(),
                        Timestamp.from(part.uploadedAt()));
            }
        });
    }

    @Override
    public Optional<UploadSession> findById(String uploadId) {
        String[] assetHolder = new String[1];
        String[] statusHolder = new String[1];
        List<UploadSession> rows = jdbc.query("SELECT * FROM upload_session WHERE upload_id=?",
                (rs, n) -> {
                    assetHolder[0] = rs.getString("asset_id");
                    statusHolder[0] = rs.getString("status");
                    UploadSession s = new UploadSession(rs.getString("upload_id"), rs.getString("file_name"),
                            rs.getLong("file_size"), rs.getString("content_type"), rs.getString("file_hash"),
                            rs.getInt("chunk_size"), toInstant(rs.getTimestamp("created_at")));
                    s.attachStorageUpload(rs.getString("storage_upload_id"));
                    return s;
                }, uploadId);
        if (rows.isEmpty()) return Optional.empty();
        UploadSession session = rows.get(0);
        Map<Integer, UploadPart> parts = new LinkedHashMap<>();
        jdbc.query("SELECT * FROM upload_part WHERE upload_id=? ORDER BY part_index",
                rs -> {
                    int index = rs.getInt("part_index");
                    parts.put(index, new UploadPart(index, rs.getString("etag"), rs.getLong("size"),
                            rs.getString("checksum"), toInstant(rs.getTimestamp("uploaded_at"))));
                }, uploadId);
        session.replaceParts(parts);
        String assetId = assetHolder[0];
        if ("ABORTED".equals(statusHolder[0])) session.markAborted();
        else if ("COMPLETED".equals(statusHolder[0]) && assetId != null && !assetId.isBlank()) {
            session.restoreCompleted(assetId);
        } else {
            // 自定义 assetId 会在上传完成前写入；只还原 ID，不把会话误判为已完成
            session.restoreAssetId(assetId);
        }
        return Optional.of(session);
    }

    @Override
    public Optional<UploadSession> findResumableByHash(String fileHash, long fileSize) {
        if (fileHash == null || fileHash.isBlank()) return Optional.empty();
        List<String> ids = jdbc.query("""
                SELECT upload_id FROM upload_session
                WHERE file_hash=? AND file_size=? AND status IN ('INITIATED','UPLOADING','FAILED')
                ORDER BY updated_at DESC LIMIT 1
                """, (rs, n) -> rs.getString(1), fileHash, fileSize);
        return ids.isEmpty() ? Optional.empty() : findById(ids.get(0));
    }

    @Override
    public List<UploadSession> findExpiredSessions(Instant before) {
        return jdbc.query("SELECT upload_id FROM upload_session WHERE status IN ('INITIATED','UPLOADING','FAILED') AND updated_at < ?",
                (rs, n) -> rs.getString(1), Timestamp.from(before)).stream()
                .map(this::findById).filter(Optional::isPresent).map(Optional::get).toList();
    }

    @Override
    public void delete(String uploadId) {
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM upload_part WHERE upload_id=?", uploadId);
            jdbc.update("DELETE FROM upload_session WHERE upload_id=?", uploadId);
        });
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? Instant.now() : timestamp.toInstant();
    }
}
