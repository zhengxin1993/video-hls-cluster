package com.bm.video.infrastructure.persistence;

import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.Locale;

/**
 * JDBC 方言抽象：默认 SQLite（本地开发/测试），生产可切换 MySQL（含 MariaDB）。
 *
 * <p>仓储层不写死 {@code ON CONFLICT} / {@code INSERT OR IGNORE}，而是走本枚举，
 * 因此同一套 DDD 仓储代码在两种数据库上行为一致。方言从 JDBC 连接元数据自动识别，
 * 不需要额外的开关配置，避免 profile 与 URL 配错导致 SQL 语法不匹配。</p>
 */
public enum SqlDialect {

    SQLITE {
        @Override
        public String upsert(String insertSql, String conflictKeys, String... updateColumns) {
            return insertSql + " ON CONFLICT(" + conflictKeys + ") DO UPDATE SET "
                    + excludedAssignments(updateColumns);
        }

        @Override
        public String insertIgnore(String insertSql) {
            return insertSql.replaceFirst("(?i)^INSERT\\s+INTO\\s+", "INSERT OR IGNORE INTO ");
        }

        @Override
        public String tableOptions() {
            return "";
        }

        @Override
        public void beforeSchema(JdbcTemplate jdbc) {
            // WAL + busy_timeout 只对 SQLite 有意义；单文件库上多进程写 avoids "database is locked"
            jdbc.execute("PRAGMA journal_mode=WAL");
            jdbc.execute("PRAGMA busy_timeout=10000");
        }

        @Override
        public void createIndexIfAbsent(JdbcTemplate jdbc, String indexName, String table, String columns) {
            jdbc.execute("CREATE INDEX IF NOT EXISTS " + indexName + " ON " + table + "(" + columns + ")");
        }
    },

    MYSQL {
        @Override
        public String upsert(String insertSql, String conflictKeys, String... updateColumns) {
            // VALUES(col) 在 MySQL 5.7/8.x 均可用（8.0.20 起标记为 deprecated，但保持兼容）
            return insertSql + " ON DUPLICATE KEY UPDATE " + valuesAssignments(updateColumns);
        }

        @Override
        public String insertIgnore(String insertSql) {
            return insertSql.replaceFirst("(?i)^INSERT\\s+INTO\\s+", "INSERT IGNORE INTO ");
        }

        @Override
        public String tableOptions() {
            return " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";
        }

        @Override
        public void beforeSchema(JdbcTemplate jdbc) {
            // MySQL 由连接池/variable 配置管理，无需 PRAGMA
        }

        @Override
        public void createIndexIfAbsent(JdbcTemplate jdbc, String indexName, String table, String columns) {
            Integer count = jdbc.query("""
                    SELECT COUNT(*) FROM information_schema.STATISTICS
                    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND INDEX_NAME=?
                    """, rs -> rs.next() ? rs.getInt(1) : 0, table, indexName);
            if (count == null || count == 0) {
                jdbc.execute("CREATE INDEX " + indexName + " ON " + table + "(" + columns + ")");
            }
        }
    };

    /** SQLite: col=excluded.col, ... */
    private static String excludedAssignments(String... columns) {
        StringBuilder sb = new StringBuilder();
        for (String column : columns) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(column).append("=excluded.").append(column);
        }
        return sb.toString();
    }

    /** MySQL: col=VALUES(col), ... */
    private static String valuesAssignments(String... columns) {
        StringBuilder sb = new StringBuilder();
        for (String column : columns) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(column).append("=VALUES(").append(column).append(')');
        }
        return sb.toString();
    }

    /**
     * 从连接元数据识别方言。找不到支持的产品名时再按 JDBC URL 兜底判断，
     * 两者都不匹配则快速失败，避免用错 SQL 语法在运行时才暴露。
     */
    public static SqlDialect detect(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            String product = nullToEmpty(meta.getDatabaseProductName()).toLowerCase(Locale.ROOT);
            String url = nullToEmpty(meta.getURL()).toLowerCase(Locale.ROOT);
            if (product.contains("sqlite") || url.contains(":sqlite:")) return SQLITE;
            if (product.contains("mysql") || product.contains("mariadb")
                    || url.contains(":mysql:") || url.contains(":mariadb:")) return MYSQL;
            throw new IllegalStateException("不支持的数据库: product=" + product + ", url=" + url
                    + "（当前仅支持 SQLite / MySQL）");
        } catch (Exception e) {
            if (e instanceof IllegalStateException illegal) throw illegal;
            throw new IllegalStateException("无法识别数据库方言", e);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public abstract String upsert(String insertSql, String conflictKeys, String... updateColumns);

    public abstract String insertIgnore(String insertSql);

    /** MySQL 建表后缀；SQLite 返回空串。 */
    public abstract String tableOptions();

    /** 建表前的连接级设置（SQLite 的 PRAGMA）。 */
    public abstract void beforeSchema(JdbcTemplate jdbc);

    /** 幂等创建索引（MySQL 的 CREATE INDEX 不支持 IF NOT EXISTS）。 */
    public abstract void createIndexIfAbsent(JdbcTemplate jdbc, String indexName, String table, String columns);
}
