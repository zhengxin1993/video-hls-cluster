package com.bm.video.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bm.video.domain.model.job.*;
import com.bm.video.domain.repository.TranscodeJobRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** JDBC 任务仓储（SQLite/MySQL 通用），唯一约束保证同一 (jobId, renditionId) 只被一个实例切片。 */
public final class JdbcTranscodeJobRepository implements TranscodeJobRepository {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper mapper;
    private final SqlDialect dialect;

    public JdbcTranscodeJobRepository(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper mapper,
                                      SqlDialect dialect) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.mapper = mapper;
        this.dialect = dialect;
    }

    @Override
    public void save(TranscodeJob job) {
        tx.executeWithoutResult(status -> {
            jdbc.update(dialect.upsert("""
                            INSERT INTO transcode_job(job_id, asset_id, source_object_key, renditions_json, hls_json,
                                async, callback_url, callback_secret, status, error_message, retry_count,
                                created_at, updated_at)
                            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                            "job_id", "status", "error_message", "retry_count", "updated_at"),
                    job.jobId(), job.assetId(), job.sourceObjectKey(), json(job.renditions()), json(job.hls()),
                    job.async(), job.callbackUrl(), job.callbackSecret(), job.status().name(),
                    job.errorMessage(), job.retryCount(),
                    Timestamp.from(job.createdAt()), Timestamp.from(job.updatedAt()));
            for (OutputArtifact out : job.outputs()) {
                jdbc.update(dialect.upsert("""
                                INSERT INTO job_output(job_id, rendition_id, resolution, codec, m3u8_url,
                                    master_m3u8_url, segment_count, object_prefix)
                                VALUES(?,?,?,?,?,?,?,?)""",
                                "job_id, rendition_id", "m3u8_url", "master_m3u8_url",
                                "segment_count", "object_prefix"),
                        job.jobId(), out.renditionId(), out.resolution().toString(), out.codec().name(),
                        out.m3u8Url(), out.masterM3u8Url(), out.segmentCount(), out.objectPrefix());
            }
        });
    }

    @Override
    public Optional<TranscodeJob> findById(String jobId) {
        List<TranscodeJob> rows = jdbc.query("SELECT * FROM transcode_job WHERE job_id=?", this::mapJob, jobId);
        if (rows.isEmpty()) return Optional.empty();
        TranscodeJob job = rows.get(0);
        for (SliceTask task : findSliceTasks(jobId)) job.addSliceTask(task);
        List<OutputArtifact> outputs = jdbc.query("SELECT * FROM job_output WHERE job_id=?", this::mapOutput, jobId);
        if (!outputs.isEmpty()) job.restoreOutputs(outputs);
        return Optional.of(job);
    }

    @Override
    public List<TranscodeJob> findAll(int limit) {
        return jdbc.query("SELECT * FROM transcode_job ORDER BY created_at DESC LIMIT ?", this::mapJob, limit);
    }

    @Override
    public boolean insertSliceTaskIfAbsent(SliceTask task) {
        return jdbc.update(dialect.insertIgnore("""
                INSERT INTO slice_task(job_id, rendition_id, object_prefix, status,
                    segment_count, error_message, updated_at) VALUES(?,?,?,?,?,?,?)"""),
                task.jobId(), task.renditionId(), task.objectPrefix(), task.status().name(),
                task.segmentCount(), task.errorMessage(), Timestamp.from(task.updatedAt())) == 1;
    }

    @Override
    public void updateSliceTask(SliceTask task) {
        jdbc.update("""
                UPDATE slice_task SET object_prefix=?, status=?, segment_count=?, error_message=?, updated_at=?
                WHERE job_id=? AND rendition_id=?
                """, task.objectPrefix(), task.status().name(), task.segmentCount(), task.errorMessage(),
                Timestamp.from(task.updatedAt()), task.jobId(), task.renditionId());
    }

    @Override
    public List<SliceTask> findSliceTasks(String jobId) {
        return jdbc.query("SELECT * FROM slice_task WHERE job_id=?", (rs, n) -> SliceTask.restore(
                rs.getString("job_id"), rs.getString("rendition_id"), rs.getString("object_prefix"),
                rs.getString("status"), rs.getInt("segment_count"), rs.getString("error_message"),
                rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant()), jobId);
    }

    private TranscodeJob mapJob(ResultSet rs, int rowNum) throws SQLException {
        List<Rendition> renditions;
        HlsOptions hls;
        try {
            renditions = mapper.readValue(rs.getString("renditions_json"), new TypeReference<>() {});
            hls = mapper.readValue(rs.getString("hls_json"), HlsOptions.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("任务 JSON 解析失败", e);
        }
        TranscodeJob job = TranscodeJob.restore(rs.getString("job_id"), rs.getString("asset_id"),
                rs.getString("source_object_key"), renditions, hls, rs.getBoolean("async"),
                rs.getString("callback_url"), rs.getString("callback_secret"),
                toInstant(rs.getTimestamp("created_at")));
        String status = rs.getString("status");
        if ("RUNNING".equals(status)) job.markRunning();
        else if ("FAILED".equals(status)) job.markFailed(rs.getString("error_message"));
        else if ("CANCELLED".equals(status)) job.markCancelled();
        return job;
    }

    private OutputArtifact mapOutput(ResultSet rs, int rowNum) throws SQLException {
        String resolution = rs.getString("resolution");
        String[] parts = resolution == null ? "0x0".split("x") : resolution.split("x");
        Resolution res = new Resolution(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        return new OutputArtifact(rs.getString("rendition_id"), res,
                Codec.parse(rs.getString("codec")), rs.getString("m3u8_url"),
                rs.getString("master_m3u8_url"), rs.getInt("segment_count"), rs.getString("object_prefix"));
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? Instant.now() : ts.toInstant();
    }
}
