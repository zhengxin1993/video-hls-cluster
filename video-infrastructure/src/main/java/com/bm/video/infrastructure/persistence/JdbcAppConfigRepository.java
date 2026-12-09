package com.bm.video.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.repository.AppConfigRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** 整份配置 JSON 化存储，revision 做乐观锁。 */
public final class JdbcAppConfigRepository implements AppConfigRepository {

    private static final String KEY = "default";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SqlDialect dialect;

    public JdbcAppConfigRepository(JdbcTemplate jdbc, ObjectMapper mapper, SqlDialect dialect) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.dialect = dialect;
    }

    @Override
    public AppConfig load() {
        List<String> jsons = jdbc.query("SELECT config_json FROM app_config WHERE config_key=?",
                (rs, n) -> rs.getString(1), KEY);
        if (jsons.isEmpty()) return null;
        try {
            return mapper.readValue(jsons.get(0), AppConfig.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法解析 app_config", e);
        }
    }

    @Override
    public int currentRevision() {
        Integer revision = jdbc.query("SELECT revision FROM app_config WHERE config_key=?",
                rs -> rs.next() ? rs.getInt(1) : 0, KEY);
        return revision == null ? 0 : revision;
    }

    @Override
    public int save(AppConfig config, int expectedRevision) {
        Integer current = jdbc.query("SELECT revision FROM app_config WHERE config_key=?",
                rs -> rs.next() ? rs.getInt(1) : 0, KEY);
        if (current == null || current != expectedRevision) {
            throw new IllegalStateException("配置已被其他实例修改，请刷新后重试（当前 revision="
                    + current + ", 提交 revision=" + expectedRevision + "）");
        }
        int nextRevision = expectedRevision + 1;
        String json;
        try {
            config.setRevision(nextRevision);
            json = mapper.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("配置序列化失败", e);
        }
        jdbc.update(dialect.upsert("""
                        INSERT INTO app_config(config_key, config_json, revision, updated_at) VALUES(?,?,?,?)""",
                        "config_key", "config_json", "revision", "updated_at"),
                KEY, json, nextRevision, Timestamp.from(Instant.now()));
        return nextRevision;
    }
}
