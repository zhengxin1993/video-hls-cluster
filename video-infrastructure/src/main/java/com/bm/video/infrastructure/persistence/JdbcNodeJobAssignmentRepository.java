package com.bm.video.infrastructure.persistence;

import com.bm.video.domain.model.job.NodeJobAssignment;
import com.bm.video.domain.repository.NodeJobAssignmentRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** 活动任务租约仓储：SQLite/MySQL 通用，任务结束即释放，避免节点下线后留下幽灵负载。 */
public final class JdbcNodeJobAssignmentRepository implements NodeJobAssignmentRepository {

    private final JdbcTemplate jdbc;
    private final SqlDialect dialect;

    public JdbcNodeJobAssignmentRepository(JdbcTemplate jdbc, SqlDialect dialect) {
        this.jdbc = jdbc;
        this.dialect = dialect;
    }

    @Override
    public void assign(String jobId, String nodeId, String assetId) {
        jdbc.update(dialect.upsert("""
                        INSERT INTO job_execution(job_id, node_id, asset_id, started_at)
                        VALUES(?,?,?,?)""",
                        "job_id", "node_id", "asset_id", "started_at"),
                jobId, nodeId, assetId, Timestamp.from(Instant.now()));
    }

    @Override
    public void release(String jobId) {
        jdbc.update("DELETE FROM job_execution WHERE job_id=?", jobId);
    }

    @Override
    public List<NodeJobAssignment> active() {
        return jdbc.query("SELECT job_id, node_id, asset_id, started_at FROM job_execution",
                (rs, n) -> {
                    Timestamp ts = rs.getTimestamp("started_at");
                    return new NodeJobAssignment(rs.getString("job_id"), rs.getString("node_id"),
                            rs.getString("asset_id"), ts == null ? null : ts.toInstant());
                });
    }

    @Override
    public int activeJobsByNode(String nodeId) {
        Integer count = jdbc.query("SELECT COUNT(*) FROM job_execution WHERE node_id=?",
                rs -> rs.next() ? rs.getInt(1) : 0, nodeId);
        return count == null ? 0 : count;
    }
}
