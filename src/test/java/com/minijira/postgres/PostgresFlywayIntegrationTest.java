package com.minijira.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises the real PostgreSQL schema and Flyway migrations in CI. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class PostgresFlywayIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("mini_jira")
            .withUsername("mini_jira")
            .withPassword("mini_jira_test_password");

    @DynamicPropertySource
    static void registerDatabaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("app.jwt.secret", () -> "testcontainers-jwt-secret-key-minimum-32-bytes-long");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesSchemaAndSeedDataInPostgres16() {
        Integer organizationCount = jdbcTemplate.queryForObject(
                "select count(*) from organizations", Integer.class);
        Integer projectCount = jdbcTemplate.queryForObject(
                "select count(*) from projects", Integer.class);
        Integer issueCount = jdbcTemplate.queryForObject(
                "select count(*) from issues", Integer.class);
        Integer invitationCount = jdbcTemplate.queryForObject(
                "select count(*) from organization_invitations", Integer.class);

        assertThat(organizationCount).isGreaterThanOrEqualTo(2);
        assertThat(projectCount).isGreaterThanOrEqualTo(2);
        assertThat(issueCount).isGreaterThanOrEqualTo(12);
        assertThat(invitationCount).isZero();
    }
}
