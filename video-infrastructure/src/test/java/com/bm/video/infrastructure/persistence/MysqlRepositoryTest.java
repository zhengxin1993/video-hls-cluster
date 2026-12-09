package com.bm.video.infrastructure.persistence;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 可选 MySQL 实测：默认跳过，设置 VIDEO_TEST_MYSQL_URL 后启用。
 *
 * <pre>
 * VIDEO_TEST_MYSQL_URL='jdbc:mysql://127.0.0.1:3306/video_hls_test?useSSL=false&amp;allowPublicKeyRetrieval=true' \
 * VIDEO_TEST_MYSQL_USER=video VIDEO_TEST_MYSQL_PASSWORD=video mvn test
 * </pre>
 *
 * 请使用独立的测试库：测试会建表并写入若干 UUID 后缀的样例数据。
 */
@EnabledIfEnvironmentVariable(named = "VIDEO_TEST_MYSQL_URL", matches = ".+")
class MysqlRepositoryTest extends AbstractJdbcRepositoryTest {

    @Override
    protected DataSource createDataSource() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        ds.setUrl(System.getenv("VIDEO_TEST_MYSQL_URL"));
        ds.setUsername(System.getenv().getOrDefault("VIDEO_TEST_MYSQL_USER", "video"));
        ds.setPassword(System.getenv().getOrDefault("VIDEO_TEST_MYSQL_PASSWORD", "video"));
        return ds;
    }

    @org.junit.jupiter.api.Test
    void detectsMysqlDialect() {
        assertEquals(SqlDialect.MYSQL, dialect);
    }
}
