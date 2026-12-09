package com.bm.video.app.config;

import com.bm.video.app.config.ClusterBootstrapper.DiscoveredEndpoint;
import com.bm.video.infrastructure.persistence.SqlDialect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.bm.video.app.config.ClusterBootstrapper.rejectSqliteWithPeers;
import static org.junit.jupiter.api.Assertions.*;

class ClusterBootstrapperTest {

    @Test
    void sqliteRejectsStartupWhenRegistryHasAnotherInstance() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> rejectSqliteWithPeers(SqlDialect.SQLITE,
                        List.of(new DiscoveredEndpoint("127.0.0.1", 8080),
                                new DiscoveredEndpoint("10.0.0.2", 8081)),
                        "127.0.0.1", 8080));

        assertTrue(error.getMessage().contains("10.0.0.2:8081"));
        assertTrue(error.getMessage().contains("共享 MySQL"));
    }

    @Test
    void sqliteAllowsSingleNodeWithOnlySelf() {
        assertDoesNotThrow(() -> rejectSqliteWithPeers(SqlDialect.SQLITE,
                List.of(new DiscoveredEndpoint("127.0.0.1", 8080)), "127.0.0.1", 8080));
        assertDoesNotThrow(() -> rejectSqliteWithPeers(SqlDialect.SQLITE,
                List.of(new DiscoveredEndpoint("127.0.0.1", -1)), "127.0.0.1", 8080));
    }

    @Test
    void mysqlAllowsMultipleInstances() {
        assertDoesNotThrow(() -> rejectSqliteWithPeers(SqlDialect.MYSQL,
                List.of(new DiscoveredEndpoint("127.0.0.1", 8080),
                        new DiscoveredEndpoint("10.0.0.2", 8080)),
                "127.0.0.1", 8080));
    }
}
