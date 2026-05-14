package com.wallet.integration;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for integration tests that need a real MySQL.
 *
 * <p>Uses the <b>singleton container pattern</b>: the {@link MySQLContainer}
 * is started exactly once for the entire JVM lifecycle (i.e. shared across
 * all subclasses), and is shut down by the JVM on exit.
 *
 * <p>This is dramatically faster than the per-class {@code @Testcontainers}
 * + {@code @Container} approach, especially in CI where many integration
 * tests run sequentially. Each Spring test context still gets a fresh schema
 * because the test-only Flyway strategy below runs {@code clean()} and then
 * {@code migrate()} against the shared container.
 *
 * <p>To use, extend this class and add {@code @SpringBootTest} on the concrete
 * test class. No {@code @Testcontainers} annotation is needed because we manage
 * the container lifecycle manually.
 */
@ActiveProfiles("testcontainers")
@Import(AbstractMySqlIntegrationTest.FlywayTestConfig.class)
public abstract class AbstractMySqlIntegrationTest {

    /**
     * Pinned image tag for reproducibility. Update intentionally, not silently.
     */
    private static final DockerImageName MYSQL_IMAGE = DockerImageName.parse("mysql:8.0.36");

    @SuppressWarnings("resource") // singleton: JVM owns the lifecycle
    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("wallet_db")
            .withUsername("test")
            .withPassword("test")
            // Speed up startup: skip the auth_socket plugin probe
            .withCommand("--default-authentication-plugin=mysql_native_password");

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    static void registerMysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @TestConfiguration
    static class FlywayTestConfig {

        @Bean
        FlywayMigrationStrategy cleanMigrateStrategy() {
            return (Flyway flyway) -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }
}
