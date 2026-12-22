package com.example.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.store.config.DatabaseConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class DatabaseConfigurationTest {
  private static final String TEST_JDBC_URL_PROPERTY = "TEST_JDBC_URL";
  private static final String TEST_JDBC_USERNAME_ENV = "TEST_JDBC_USERNAME";
  private static final String TEST_JDBC_PASSWORD_ENV = "TEST_JDBC_PASSWORD";
  private static final String DATABASE_URL_PROPERTY = "DATABASE_URL";
  private static final String JDBC_DATABASE_URL_PROPERTY = "JDBC_DATABASE_URL";
  private static final String JDBC_DATABASE_USERNAME_PROPERTY = "JDBC_DATABASE_USERNAME";
  private static final String JDBC_DATABASE_PASSWORD_PROPERTY = "JDBC_DATABASE_PASSWORD";
  private static final String SPRING_DATASOURCE_URL_PROPERTY = "spring.datasource.url";
  private static final String SPRING_DATASOURCE_USERNAME_PROPERTY = "spring.datasource.username";
  private static final String SPRING_DATASOURCE_PASSWORD_PROPERTY = "spring.datasource.password";
  private static final String JDBC_PREFIX = "jdbc:";
  private static final String POSTGRES_URL_PREFIX = "postgres://";
  private static final String JDBC_POSTGRES_PREFIX = "jdbc:postgresql://";
  private static final String DEFAULT_SPRING_URL = "jdbc:postgresql://localhost:5432/store_java";
  private static final String TEST_URL = System.getenv(TEST_JDBC_URL_PROPERTY);
  private static final String TEST_USERNAME =
      System.getenv().getOrDefault(TEST_JDBC_USERNAME_ENV, "postgres");
  private static final String TEST_PASSWORD =
      System.getenv().getOrDefault(TEST_JDBC_PASSWORD_ENV, "postgres");

  @Test
  @DisplayName(
      "app.database-config AC1: postgres DATABASE_URL becomes JDBC and retains target database credentials")
  void AC1_postgresUrlBecomesJdbcAndRetainsCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + TEST_USERNAME
            + ":"
            + TEST_PASSWORD
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath()
            + "?ApplicationName=quality";

    try (HikariDataSource dataSource =
        dataSource(
            new DatabaseConfiguration(
                new MockEnvironment().withProperty(DATABASE_URL_PROPERTY, databaseUrl)))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath()
                  + "?ApplicationName=quality");
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC2: TEST_JDBC_URL and explicit JDBC URLs take precedence over application defaults")
  void AC2_testDatabaseTakesPrecedenceOverApplicationUrls() {
    String selectedUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=test-priority";
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(TEST_JDBC_URL_PROPERTY, selectedUrl)
            .withProperty(
                SPRING_DATASOURCE_URL_PROPERTY, TEST_URL + "?ApplicationName=spring-priority")
            .withProperty(JDBC_DATABASE_URL_PROPERTY, TEST_URL + "?ApplicationName=jdbc-priority")
            .withProperty(DATABASE_URL_PROPERTY, "postgres://unused:unused@localhost:5432/unused")
            .withProperty(SPRING_DATASOURCE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(SPRING_DATASOURCE_PASSWORD_PROPERTY, TEST_PASSWORD);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(selectedUrl);
    }

    String explicitJdbcUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=jdbc-priority";
    MockEnvironment jdbcEnvironment =
        new MockEnvironment()
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, DEFAULT_SPRING_URL)
            .withProperty(JDBC_DATABASE_URL_PROPERTY, explicitJdbcUrl)
            .withProperty(
                DATABASE_URL_PROPERTY,
                POSTGRES_URL_PREFIX
                    + TEST_USERNAME
                    + ":"
                    + TEST_PASSWORD
                    + "@"
                    + URI.create(TEST_URL.substring(JDBC_PREFIX.length())).getAuthority()
                    + URI.create(TEST_URL.substring(JDBC_PREFIX.length())).getPath())
            .withProperty(SPRING_DATASOURCE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(SPRING_DATASOURCE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(jdbcEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(explicitJdbcUrl);
    }

    String springUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=spring-priority";
    MockEnvironment springEnvironment =
        new MockEnvironment()
            .withProperty(TEST_JDBC_URL_PROPERTY, " ")
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, springUrl)
            .withProperty(
                JDBC_DATABASE_URL_PROPERTY,
                TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=jdbc-lower")
            .withProperty(SPRING_DATASOURCE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(SPRING_DATASOURCE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(springEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(springUrl);
    }

    MockEnvironment scaffoldEnvironment =
        new MockEnvironment()
            .withProperty(TEST_JDBC_URL_PROPERTY, " ")
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, DEFAULT_SPRING_URL)
            .withProperty(JDBC_DATABASE_URL_PROPERTY, TEST_URL)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(scaffoldEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(TEST_URL);
    }

    String springOnlyUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=spring-only";
    MockEnvironment springOnlyEnvironment =
        new MockEnvironment()
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, springOnlyUrl)
            .withProperty(SPRING_DATASOURCE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(SPRING_DATASOURCE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource =
        dataSource(new DatabaseConfiguration(springOnlyEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(springOnlyUrl);
    }

    String sameTargetUrl =
        "jdbc:postgresql://localhost:5432/store_java?ApplicationName=identical-explicit";
    MockEnvironment identicalEnvironment =
        new MockEnvironment()
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, sameTargetUrl)
            .withProperty(JDBC_DATABASE_URL_PROPERTY, sameTargetUrl)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource =
        dataSource(new DatabaseConfiguration(identicalEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(sameTargetUrl);
    }

    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String postgresSpringUrl =
        POSTGRES_URL_PREFIX
            + TEST_USERNAME
            + ":"
            + TEST_PASSWORD
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath();
    MockEnvironment identicalPostgresEnvironment =
        new MockEnvironment()
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, postgresSpringUrl)
            .withProperty(JDBC_DATABASE_URL_PROPERTY, postgresSpringUrl);
    try (HikariDataSource dataSource =
        dataSource(new DatabaseConfiguration(identicalPostgresEnvironment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath());
    }

    MockEnvironment blankSpringEnvironment =
        new MockEnvironment()
            .withProperty(TEST_JDBC_URL_PROPERTY, " ")
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, " ")
            .withProperty(JDBC_DATABASE_URL_PROPERTY, TEST_URL)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);
    try (HikariDataSource dataSource =
        dataSource(new DatabaseConfiguration(blankSpringEnvironment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(TEST_URL);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC2: blank explicit JDBC URL falls through to the configured target DATABASE_URL")
  void AC2_blankExplicitJdbcUsesTargetDatabaseUrl() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + TEST_USERNAME
            + ":"
            + TEST_PASSWORD
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath();
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(TEST_JDBC_URL_PROPERTY, " ")
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, DEFAULT_SPRING_URL)
            .withProperty(JDBC_DATABASE_URL_PROPERTY, " ")
            .withProperty(DATABASE_URL_PROPERTY, databaseUrl);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath());
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: postgresql URLs without user info use explicit target credentials and default port")
  void AC1_postgresqlUrlWithoutUserInfoUsesTargetCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    assertThat(jdbcUri.getPort()).isEqualTo(5432);
    String databaseUrl =
        "postgresql://"
            + jdbcUri.getHost()
            + jdbcUri.getPath()
            + "?ApplicationName=quality-no-user";
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(DATABASE_URL_PROPERTY, databaseUrl)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + jdbcUri.getPath()
                  + "?ApplicationName=quality-no-user");
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: DATABASE_URL without credentials uses the configured local store fallback")
  void AC1_databaseUrlWithoutCredentialsUsesLocalFallbackCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    assertThat(jdbcUri.getPath()).isEqualTo("/store_java");
    String databaseUrl =
        POSTGRES_URL_PREFIX + jdbcUri.getHost() + ":" + jdbcUri.getPort() + "/store_java";
    MockEnvironment environment =
        new MockEnvironment().withProperty(DATABASE_URL_PROPERTY, databaseUrl);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX + jdbcUri.getHost() + ":" + jdbcUri.getPort() + "/store_java");
      assertThat(dataSource.getUsername()).isEqualTo("store");
      assertThat(dataSource.getPassword()).isEqualTo("store");
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: postgres URLs with username only retain the URL username and use target password")
  void AC1_postgresUrlWithUsernameOnlyUsesTargetPassword() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + TEST_USERNAME
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath();
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(DATABASE_URL_PROPERTY, databaseUrl)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config review: postgres query options and URI-encoded credentials are preserved")
  void review_preservesQueryOptionsAndDecodesCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + encodeUri(TEST_USERNAME)
            + ":"
            + encodeUri(TEST_PASSWORD)
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath()
            + "?sslmode=disable&ApplicationName=quality";
    MockEnvironment environment =
        new MockEnvironment().withProperty(DATABASE_URL_PROPERTY, databaseUrl);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath()
                  + "?sslmode=disable&ApplicationName=quality");
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: percent-encoded URL credentials decode and an empty query is omitted")
  void AC1_decodesEncodedCredentialsAndOmitsEmptyQuery() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + encodeFirstCharacter(TEST_USERNAME)
            + ":"
            + encodeFirstCharacter(TEST_PASSWORD)
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath()
            + "?";
    MockEnvironment environment =
        new MockEnvironment().withProperty(DATABASE_URL_PROPERTY, databaseUrl);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath());
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: empty URL credential fields use explicit target credentials")
  void AC1_emptyUrlCredentialsUseExplicitTargetCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + ":@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath();
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(DATABASE_URL_PROPERTY, databaseUrl)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              JDBC_POSTGRES_PREFIX
                  + jdbcUri.getHost()
                  + ":"
                  + jdbcUri.getPort()
                  + jdbcUri.getPath());
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC1: blank explicit credentials fall through to credentials embedded in DATABASE_URL")
  void AC1_blankEnvironmentCredentialsUseUrlCredentials() {
    URI jdbcUri = URI.create(TEST_URL.substring(JDBC_PREFIX.length()));
    String databaseUrl =
        POSTGRES_URL_PREFIX
            + TEST_USERNAME
            + ":"
            + TEST_PASSWORD
            + "@"
            + jdbcUri.getHost()
            + ":"
            + jdbcUri.getPort()
            + jdbcUri.getPath();
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(DATABASE_URL_PROPERTY, databaseUrl)
            .withProperty(SPRING_DATASOURCE_USERNAME_PROPERTY, " ")
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, " ")
            .withProperty(SPRING_DATASOURCE_PASSWORD_PROPERTY, " ")
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, " ");

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
      assertThat(dataSource.getPassword()).isEqualTo(TEST_PASSWORD);
    }
  }

  @Test
  @DisplayName(
      "app.database-config AC3: PORT is honored when present and defaults to the source port 3000")
  void AC3_portUsesConfiguredValueOrSourceDefault() throws Exception {
    var loader = new YamlPropertySourceLoader();
    var application =
        loader.load("application", new ClassPathResource("application.yml")).getFirst();
    MutablePropertySources configuredSources = new MutablePropertySources();
    configuredSources.addFirst(new MapPropertySource("configured-port", Map.of("PORT", "43127")));
    configuredSources.addLast(application);
    assertThat(new PropertySourcesPropertyResolver(configuredSources).getProperty("server.port"))
        .isEqualTo("43127");

    MutablePropertySources defaultSources = new MutablePropertySources();
    defaultSources.addLast(application);
    assertThat(new PropertySourcesPropertyResolver(defaultSources).getProperty("server.port"))
        .isEqualTo("3000");
  }

  @Test
  @DisplayName(
      "app.database-config AC4: an unset DATABASE_URL allows the explicit target JDBC URL to remain usable")
  void AC4_unsetDatabaseUrlAllowsExplicitTargetJdbcUrl() {
    String selectedUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "ApplicationName=jdbc-default";
    MockEnvironment environment =
        new MockEnvironment()
            .withProperty(JDBC_DATABASE_URL_PROPERTY, selectedUrl)
            .withProperty(SPRING_DATASOURCE_URL_PROPERTY, DEFAULT_SPRING_URL)
            .withProperty(JDBC_DATABASE_USERNAME_PROPERTY, TEST_USERNAME)
            .withProperty(JDBC_DATABASE_PASSWORD_PROPERTY, TEST_PASSWORD);

    try (HikariDataSource dataSource = dataSource(new DatabaseConfiguration(environment))) {
      assertThat(dataSource.getJdbcUrl()).isEqualTo(selectedUrl);
      assertThat(dataSource.getUsername()).isEqualTo(TEST_USERNAME);
    }
  }

  private HikariDataSource dataSource(DatabaseConfiguration configuration) {
    return (HikariDataSource) configuration.dataSource();
  }

  private static String encodeUri(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static String encodeFirstCharacter(String value) {
    return String.format("%%%02X", (int) value.charAt(0)) + encodeUri(value.substring(1));
  }
}
