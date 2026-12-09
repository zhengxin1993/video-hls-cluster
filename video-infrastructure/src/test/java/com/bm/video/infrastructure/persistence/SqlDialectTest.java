package com.bm.video.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

class SqlDialectTest {

    @Test
    void sqliteSqlUsesOnConflictAndInsertOrIgnore() {
        String insert = "INSERT INTO t(a, b) VALUES(?, ?)";
        String upsert = SqlDialect.SQLITE.upsert(insert, "a", "b", "c");
        assertEquals(insert + " ON CONFLICT(a) DO UPDATE SET b=excluded.b, c=excluded.c", upsert);
        assertEquals("INSERT OR IGNORE INTO t(a, b) VALUES(?, ?)",
                SqlDialect.SQLITE.insertIgnore(insert));
        assertEquals("", SqlDialect.SQLITE.tableOptions());
    }

    @Test
    void mysqlSqlUsesOnDuplicateKeyAndInsertIgnore() {
        String insert = "INSERT INTO t(a, b) VALUES(?, ?)";
        String upsert = SqlDialect.MYSQL.upsert(insert, "a, b", "c", "d");
        assertEquals(insert + " ON DUPLICATE KEY UPDATE c=VALUES(c), d=VALUES(d)", upsert);
        assertEquals("INSERT IGNORE INTO t(a, b) VALUES(?, ?)",
                SqlDialect.MYSQL.insertIgnore(insert));
        assertTrue(SqlDialect.MYSQL.tableOptions().contains("ENGINE=InnoDB"));
        assertTrue(SqlDialect.MYSQL.tableOptions().contains("utf8mb4"));
    }

    @Test
    void detectsDialectFromJdbcMetadata() {
        SingleConnectionDataSource ds = new SingleConnectionDataSource("jdbc:sqlite::memory:", true);
        try {
            assertEquals(SqlDialect.SQLITE, SqlDialect.detect(ds));
        } finally {
            ds.destroy();
        }
    }
}
