package com.example.store.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DatabaseConfigurationUrlParsingTest {
  @Test
  @DisplayName(
      "app.database-config: UTF-8 URL credentials preserve raw Unicode, literal plus, and encoded colons")
  void decodesUtf8CredentialsWithoutFormDecodingPlusOrEncodedColons() {
    DatabaseConfiguration.UrlParts urlParts =
        DatabaseConfiguration.toJdbcUrl("postgres://usér+name:p%3Ass+word@localhost:5432/store");

    assertThat(urlParts.username()).isEqualTo("usér+name");
    assertThat(urlParts.password()).isEqualTo("p:ss+word");
  }

  @Test
  @DisplayName("app.database-config: a raw colon in URI user-info remains part of the password")
  void retainsRawColonsInPassword() {
    DatabaseConfiguration.UrlParts urlParts =
        DatabaseConfiguration.toJdbcUrl("postgres://store:pa:ss@localhost:5432/store");

    assertThat(urlParts.username()).isEqualTo("store");
    assertThat(urlParts.password()).isEqualTo("pa:ss");
  }

  @Test
  @DisplayName("app.database-config: malformed URL escapes remain explicit errors")
  void rejectsMalformedPercentEscapes() {
    assertThatThrownBy(
            () -> DatabaseConfiguration.toJdbcUrl("postgres://user:bad%ZZ@localhost:5432/store"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
