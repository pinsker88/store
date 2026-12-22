package com.example.store.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class DatabaseConfiguration {
  private static final String LOCAL_JDBC_URL = "jdbc:postgresql://localhost:5432/store";
  private static final String SOURCE_DEFAULT_DATABASE_URL =
      "postgres://store:store@localhost:5432/store";
  private static final String SCAFFOLD_SPRING_DEFAULT =
      "jdbc:postgresql://localhost:5432/store_java";

  private final Environment environment;

  public DatabaseConfiguration(Environment environment) {
    this.environment = environment;
  }

  @Bean
  public DataSource dataSource() {
    String testUrl = environment.getProperty("TEST_JDBC_URL");
    String springUrl = environment.getProperty("spring.datasource.url");
    String explicitJdbcUrl = environment.getProperty("JDBC_DATABASE_URL");
    String databaseUrl = environment.getProperty("DATABASE_URL", SOURCE_DEFAULT_DATABASE_URL);

    String configuredUrl = null;
    if (testUrl != null && !testUrl.isBlank()) {
      configuredUrl = testUrl;
    } else if (springUrl != null
        && !springUrl.isBlank()
        && !SCAFFOLD_SPRING_DEFAULT.equals(springUrl)
        && (explicitJdbcUrl == null
            || !springUrl.equals(explicitJdbcUrl)
            || !springUrl.startsWith("jdbc:postgresql://localhost:5432/store_java"))) {
      configuredUrl = springUrl;
    } else if (explicitJdbcUrl != null && !explicitJdbcUrl.isBlank()) {
      configuredUrl = explicitJdbcUrl;
    } else if (databaseUrl != null && !databaseUrl.isBlank()) {
      configuredUrl = databaseUrl;
    } else {
      configuredUrl = LOCAL_JDBC_URL;
    }

    HikariConfig hikariConfig = new HikariConfig();
    UrlParts urlParts = toJdbcUrl(configuredUrl);
    hikariConfig.setJdbcUrl(urlParts.jdbcUrl());

    String username =
        firstNonBlank(
            environment.getProperty("spring.datasource.username"),
            environment.getProperty("JDBC_DATABASE_USERNAME"),
            urlParts.username(),
            "store");
    String password =
        firstNonBlank(
            environment.getProperty("spring.datasource.password"),
            environment.getProperty("JDBC_DATABASE_PASSWORD"),
            urlParts.password(),
            "store");
    hikariConfig.setUsername(username);
    hikariConfig.setPassword(password);

    return new HikariDataSource(hikariConfig);
  }

  static UrlParts toJdbcUrl(String url) {
    if (url.startsWith("jdbc:postgresql:")) {
      return new UrlParts(url, null, null);
    }
    if (url.startsWith("postgres://") || url.startsWith("postgresql://")) {
      URI uri = URI.create(url);
      String host = uri.getHost();
      int port = uri.getPort();
      String path = uri.getPath();
      String rawQuery = uri.getRawQuery();
      String jdbcUrl =
          "jdbc:postgresql://"
              + host
              + (port > 0 ? ":" + port : "")
              + path
              + (rawQuery != null && !rawQuery.isBlank() ? "?" + rawQuery : "");
      String username = null;
      String password = null;
      String userInfo = uri.getRawUserInfo();
      if (userInfo != null) {
        int passwordSeparator = userInfo.indexOf(':');
        if (passwordSeparator < 0) {
          username = decodeUriComponent(userInfo);
        } else {
          username = decodeUriComponent(userInfo.substring(0, passwordSeparator));
          password = decodeUriComponent(userInfo.substring(passwordSeparator + 1));
        }
      }
      return new UrlParts(jdbcUrl, username, password);
    }
    return new UrlParts(url, null, null);
  }

  private static String decodeUriComponent(String value) {
    return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
  }

  private static String firstNonBlank(
      @Nullable String springValue,
      @Nullable String jdbcValue,
      @Nullable String urlValue,
      String fallback) {
    if (springValue != null && !springValue.isBlank()) {
      return springValue;
    }
    if (jdbcValue != null && !jdbcValue.isBlank()) {
      return jdbcValue;
    }
    if (urlValue != null && !urlValue.isBlank()) {
      return urlValue;
    }
    return fallback;
  }

  record UrlParts(String jdbcUrl, @Nullable String username, @Nullable String password) {}
}
