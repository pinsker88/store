package com.example.store;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for tests that need the database. When TEST_JDBC_URL is set (a scratch database, for
 * example the one from docker/compose.scratch.yaml, loaded with the original schema and seed) it is
 * used as is. Otherwise a PostgreSQL Testcontainer is started and loaded from
 * src/test/resources/schema/*.sql.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public abstract class IntegrationTest {

  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine").withInitScript("schema/001-schema.sql");

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    @Nullable String url = System.getenv("TEST_JDBC_URL");
    if (url != null && !url.isBlank()) {
      registry.add("spring.datasource.url", () -> url);
      registry.add(
          "spring.datasource.username",
          () -> System.getenv().getOrDefault("TEST_JDBC_USERNAME", "postgres"));
      registry.add(
          "spring.datasource.password",
          () -> System.getenv().getOrDefault("TEST_JDBC_PASSWORD", "postgres"));
      return;
    }
    POSTGRES.start();
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }
}
