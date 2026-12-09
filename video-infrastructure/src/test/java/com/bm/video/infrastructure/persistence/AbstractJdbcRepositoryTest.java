package com.bm.video.infrastructure.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.bm.video.domain.model.asset.VideoAsset;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.SliceTask;
import com.bm.video.domain.model.job.TranscodeJob;
import com.bm.video.domain.model.upload.UploadSession;
import com.bm.video.domain.model.upload.UploadStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 一套仓储断言，分别由 SQLite（默认）与 MySQL（可选）继承运行，
 * 用来验证方言抽象后两种数据库上的 upsert / insert-ignore / 幂等语义一致。
 */
abstract class AbstractJdbcRepositoryTest {

    protected JdbcTemplate jdbc;
    protected TransactionTemplate tx;
    protected ObjectMapper mapper;
    protected SqlDialect dialect;

    private DataSource dataSource;

    protected abstract DataSource createDataSource();

    @BeforeEach
    void setUp() {
        dataSource = createDataSource();
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        mapper = new ObjectMapper().findAndRegisterModules();
        dialect = SqlDialect.detect(dataSource);
        SchemaInitializer.initialize(jdbc, dialect);
        // 建表必须幂等，重复初始化不能报错
        SchemaInitializer.initialize(jdbc, dialect);
    }

    @AfterEach
    void tearDown() {
        if (dataSource instanceof SingleConnectionDataSource single) single.destroy();
    }

    @Test
    void sessionAndPartsUpsertAreIdempotent() {
        JdbcUploadSessionRepository repo = new JdbcUploadSessionRepository(jdbc, tx, dialect);
        UploadSession session = new UploadSession("up-" + suffix(), "demo.mp4", 4096,
                "video/mp4", "hash-" + suffix(), 1024, Instant.now());
        session.attachStorageUpload("mpu-1");
        session.recordPart(0, "etag-0", 1024, "sum-0");
        repo.save(session);
        repo.save(session); // 同参数重复保存走 upsert

        UploadSession loaded = repo.findById(session.uploadId()).orElseThrow();
        assertEquals("mpu-1", loaded.storageUploadId());
        assertEquals("etag-0", loaded.parts().get(0).etag());
        assertTrue(repo.findResumableByHash(session.fileHash(), 4096).isPresent());
    }

    @Test
    void customAssetIdOnUnfinishedSessionDoesNotBreakReload() {
        JdbcUploadSessionRepository repo = new JdbcUploadSessionRepository(jdbc, tx, dialect);
        UploadSession session = new UploadSession("up-" + suffix(), "demo.mp4", 4096,
                "video/mp4", "hash-" + suffix(), 1024, Instant.now());
        session.attachStorageUpload("mpu-2");
        session.assignAssetId("demo-" + suffix());
        session.markUploading();
        repo.save(session);

        UploadSession loaded = repo.findById(session.uploadId()).orElseThrow();
        assertEquals(session.assetId(), loaded.assetId());
        assertEquals(UploadStatus.UPLOADING, loaded.status());
        assertEquals(0, loaded.parts().size());
    }

    @Test
    void sliceTaskInsertIfAbsentOnlyAcceptsFirstWriter() {
        JdbcTranscodeJobRepository repo = new JdbcTranscodeJobRepository(jdbc, tx, mapper, dialect);
        String jobId = "job-" + suffix();
        TranscodeJob job = new TranscodeJob(jobId, jobId, "raw/demo.mp4",
                java.util.List.of(Rendition.of("r720", 1280, 720,
                        com.bm.video.domain.model.job.Codec.H264)), HlsOptions.defaults(),
                false, null, null, Instant.now());
        repo.save(job);
        repo.save(job);

        SliceTask task = new SliceTask(job.jobId(), "r720", "hls/jobs/r720");
        assertTrue(repo.insertSliceTaskIfAbsent(task));
        assertFalse(repo.insertSliceTaskIfAbsent(task));
        assertEquals(1, repo.findSliceTasks(job.jobId()).size());
    }

    @Test
    void appConfigUpsertKeepsRevision() {
        JdbcAppConfigRepository repo = new JdbcAppConfigRepository(jdbc, mapper, dialect);
        assertNull(repo.load());
        // 首次初始化使用 expectedRevision=0（与 ConfigApplicationService 一致）
        assertEquals(1, repo.save(new AppConfig(), 0));
        AppConfig loaded = repo.load();
        assertNotNull(loaded);
        assertEquals(1, loaded.getRevision());
        assertEquals(2, repo.save(loaded, 1));
        assertThrows(IllegalStateException.class, () -> repo.save(loaded, 1));
    }

    @Test
    void videoAssetSaveIfAbsentRejectsHistoricalAssetId() {
        JdbcVideoAssetRepository repo = new JdbcVideoAssetRepository(jdbc, dialect);
        String checksum = "sha-" + suffix();
        VideoAsset asset = new VideoAsset("asset-" + suffix(), "up-1", "raw/demo.mp4",
                "demo.mp4", 4096, "video/mp4", checksum, Instant.now());
        assertTrue(repo.saveIfAbsent(asset));
        assertFalse(repo.saveIfAbsent(asset));
        assertTrue(repo.findByChecksum(checksum).isPresent());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM video_asset WHERE asset_id=?", Integer.class, asset.assetId()));
    }

    protected static String suffix() {
        return java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
