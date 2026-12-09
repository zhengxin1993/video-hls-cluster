package com.bm.video.infrastructure.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 启动时幂等建表。默认 SQLite 文件位于 ./data/video-hls.db；
 * 切换到 MySQL profile 后同一套 DDL 会附加 InnoDB / utf8mb4 选项。
 */
public final class SchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    private SchemaInitializer() {}

    public static void initialize(JdbcTemplate jdbc, SqlDialect dialect) {
        dialect.beforeSchema(jdbc);

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS upload_session (
                    upload_id VARCHAR(64) PRIMARY KEY,
                    file_name TEXT, file_size BIGINT, content_type TEXT, file_hash VARCHAR(128),
                    chunk_size INT, total_chunks INT, status VARCHAR(20),
                    storage_upload_id TEXT, asset_id TEXT,
                    created_at TIMESTAMP, updated_at TIMESTAMP
                )""");
        dialect.createIndexIfAbsent(jdbc, "idx_upload_hash", "upload_session", "file_hash, file_size");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS upload_part (
                    upload_id VARCHAR(64) NOT NULL, part_index INT NOT NULL,
                    etag TEXT, size BIGINT, checksum TEXT, uploaded_at TIMESTAMP,
                    PRIMARY KEY (upload_id, part_index)
                )""");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS video_asset (
                    asset_id VARCHAR(64) PRIMARY KEY, upload_id VARCHAR(64), object_key TEXT,
                    file_name TEXT, size BIGINT, content_type TEXT, checksum TEXT, created_at TIMESTAMP
                )""");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS transcode_job (
                    job_id VARCHAR(64) PRIMARY KEY, asset_id VARCHAR(64), source_object_key TEXT,
                    renditions_json TEXT, hls_json TEXT, async BOOLEAN,
                    callback_url TEXT, callback_secret TEXT, status VARCHAR(20),
                    error_message TEXT, retry_count INT, created_at TIMESTAMP, updated_at TIMESTAMP
                )""");
        dialect.createIndexIfAbsent(jdbc, "idx_job_status", "transcode_job", "status, created_at");

        // 活动任务租约：跨节点统计「谁在处理哪些视频」，同时作为加权分片策略的负载输入
        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS job_execution (
                    job_id VARCHAR(64) PRIMARY KEY, node_id VARCHAR(128) NOT NULL,
                    asset_id VARCHAR(64), started_at TIMESTAMP
                )""");
        dialect.createIndexIfAbsent(jdbc, "idx_job_execution_node", "job_execution", "node_id");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS slice_task (
                    job_id VARCHAR(64) NOT NULL, rendition_id VARCHAR(64) NOT NULL,
                    object_prefix TEXT, status VARCHAR(20), segment_count INT,
                    error_message TEXT, updated_at TIMESTAMP,
                    PRIMARY KEY (job_id, rendition_id)
                )""");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS job_output (
                    job_id VARCHAR(64) NOT NULL, rendition_id VARCHAR(64) NOT NULL,
                    resolution TEXT, codec TEXT, m3u8_url TEXT, master_m3u8_url TEXT,
                    segment_count INT, object_prefix TEXT,
                    PRIMARY KEY (job_id, rendition_id)
                )""");

        create(jdbc, dialect, """
                CREATE TABLE IF NOT EXISTS app_config (
                    config_key VARCHAR(64) PRIMARY KEY, config_json TEXT NOT NULL,
                    revision INT NOT NULL, updated_at TIMESTAMP
                )""");

        log.info("{} schema ready (upload / asset / job / slice / config)", dialect);
    }

    private static void create(JdbcTemplate jdbc, SqlDialect dialect, String ddl) {
        jdbc.execute(ddl + dialect.tableOptions());
    }
}
