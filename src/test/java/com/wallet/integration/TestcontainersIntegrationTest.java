package com.wallet.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke integration test against a real MySQL container.
 *
 * <p>Verifies three things end-to-end:
 * <ol>
 *   <li>The Testcontainers MySQL image started and is reachable.</li>
 *   <li>Spring Boot wired the datasource against that container.</li>
 *   <li>Flyway migrations actually executed — i.e. the tables exist
 *       in the live MySQL, not in some H2 mock.</li>
 * </ol>
 *
 * <p>If this test passes in CI, the wiring "compose-style local dev →
 * Testcontainers in CI" is proven correct.
 */
@SpringBootTest
class TestcontainersIntegrationTest extends AbstractMySqlIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void mysqlContainerIsRunningAndSchemaApplied() throws Exception {
        assertThat(MYSQL.isRunning()).as("MySQL container running").isTrue();

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES "
                             + "WHERE TABLE_SCHEMA = DATABASE() ORDER BY TABLE_NAME")) {

            java.util.List<String> tables = new java.util.ArrayList<>();
            while (rs.next()) {
                tables.add(rs.getString(1).toLowerCase());
            }
            assertThat(tables)
                    .as("Flyway should have created the three core tables")
                    .contains("users", "accounts", "transactions");
        }
    }
}
