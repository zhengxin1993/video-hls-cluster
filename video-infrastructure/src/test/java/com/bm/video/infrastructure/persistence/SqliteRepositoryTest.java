package com.bm.video.infrastructure.persistence;

import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 默认测试数据库：内存 SQLite，每个测试独立实例。 */
class SqliteRepositoryTest extends AbstractJdbcRepositoryTest {

    @Override
    protected DataSource createDataSource() {
        SingleConnectionDataSource ds = new SingleConnectionDataSource("jdbc:sqlite::memory:", true);
        ds.setAutoCommit(true);
        return ds;
    }

    @org.junit.jupiter.api.Test
    void detectsSqliteDialect() {
        assertEquals(SqlDialect.SQLITE, dialect);
    }
}
