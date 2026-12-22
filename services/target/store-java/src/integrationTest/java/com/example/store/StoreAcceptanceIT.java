package com.example.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Objects;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPOutputStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

/** Store acceptance tests using synthetic data in a schema isolated to this suite. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StoreAcceptanceIT {
  private static final String SCHEMA = "quality_issue12";
  private static final String STORE_PATH = "/stores";
  private static final String JSON = "application/json";
  private static final String NAME_FIELD = "name";
  private static final String LOCATION_FIELD = "location";
  private static final String STORE_COUNT_QUERY = "select count(*) from stores";
  private static final String NOT_FOUND_BODY = "{\"error\":\"Not found\"}";
  private static final String INVALID_REQUEST_BODY = "{\"error\":\"Invalid request\"}";
  private static final String MALFORMED_JSON_BODY = "{\"error\":\"Malformed JSON\"}";
  private static final String OBJECT_BODY_ERROR =
      "{\"error\":\"Request body must be a JSON object\"}";
  private static final String EMPTY_NAME_ERROR = "{\"error\":\"name must be a non-empty string\"}";
  private static final String CONTENT_ENCODING_HEADER = "Content-Encoding";
  private static final String MISSING_STORE_ID = "/999999999999999";
  private static final String TEST_URL = System.getenv("TEST_JDBC_URL");
  private static final String TEST_USERNAME =
      System.getenv().getOrDefault("TEST_JDBC_USERNAME", "postgres");
  private static final String TEST_PASSWORD =
      System.getenv().getOrDefault("TEST_JDBC_PASSWORD", "postgres");
  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine").withInitScript("schema/001-schema.sql");
  private static final boolean SCRATCH_DATABASE = TEST_URL != null && !TEST_URL.isBlank();
  private static final String ISOLATED_URL = configureDatabase();

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private HikariDataSource dataSource;

  private static String configureDatabase() {
    String databaseUrl;
    String username;
    String password;
    if (SCRATCH_DATABASE) {
      databaseUrl = TEST_URL;
      username = TEST_USERNAME;
      password = TEST_PASSWORD;
    } else {
      POSTGRES.start();
      databaseUrl = POSTGRES.getJdbcUrl();
      username = POSTGRES.getUsername();
      password = POSTGRES.getPassword();
    }

    try (Connection connection = DriverManager.getConnection(databaseUrl, username, password);
        Statement statement = connection.createStatement()) {
      statement.execute("drop schema if exists " + SCHEMA + " cascade");
      statement.execute("create schema " + SCHEMA);
    } catch (SQLException exception) {
      throw new ExceptionInInitializerError("Could not create the isolated store test schema");
    }

    String isolatedUrl =
        databaseUrl + (databaseUrl.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA;
    try (Connection connection = DriverManager.getConnection(isolatedUrl, username, password)) {
      ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema/001-schema.sql"));
    } catch (SQLException exception) {
      throw new ExceptionInInitializerError("Could not initialize the isolated store test schema");
    }
    return isolatedUrl;
  }

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", () -> ISOLATED_URL);
    registry.add("spring.datasource.username", StoreAcceptanceIT::username);
    registry.add("spring.datasource.password", StoreAcceptanceIT::password);
  }

  private static String username() {
    return SCRATCH_DATABASE ? TEST_USERNAME : POSTGRES.getUsername();
  }

  private static String password() {
    return SCRATCH_DATABASE ? TEST_PASSWORD : POSTGRES.getPassword();
  }

  @BeforeEach
  void clearSyntheticRows() {
    jdbcTemplate.update("delete from products");
    jdbcTemplate.update("delete from stores");
  }

  @AfterAll
  void closeDatabase() throws SQLException {
    dataSource.close();
    if (SCRATCH_DATABASE) {
      try (Connection connection =
              DriverManager.getConnection(TEST_URL, TEST_USERNAME, TEST_PASSWORD);
          Statement statement = connection.createStatement()) {
        statement.execute("drop schema if exists " + SCHEMA + " cascade");
      }
    } else {
      POSTGRES.stop();
    }
  }

  @Test
  @DisplayName(
      "store-controller AC1, store-service AC1, store-repository AC1: stores are listed by ascending"
          + " id")
  void AC1_listsStoresInIdOrder() throws Exception {
    long laterId = insertStore("Synthetic later", "Synthetic South");
    long earlierId = insertStore("Synthetic earlier", "Synthetic North");

    mockMvc
        .perform(get(STORE_PATH))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    "[{\"id\":"
                        + laterId
                        + ",\"name\":\"Synthetic later\",\"location\":\"Synthetic South\"},"
                        + "{\"id\":"
                        + earlierId
                        + ",\"name\":\"Synthetic earlier\","
                        + "\"location\":\"Synthetic North\"}]"));
  }

  @Test
  @DisplayName(
      "store-controller AC2, store-service AC1, store-repository AC2, store-entity AC2 and AC3,"
          + " store-dto AC1, AC2 and AC3: create persists only the named store values")
  void AC2_createsStoreAndPersistsOnlyAcceptedFields() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(STORE_PATH)
                    .contentType(JSON)
                    .content(
                        "{\"name\":\"Synthetic East\",\"location\":\"Synthetic District\","
                            + "\"id\":900,\"ignored\":\"Synthetic ignored\"}"))
            .andExpect(status().isCreated())
            .andExpect(
                content()
                    .json("{\"name\":\"Synthetic East\"," + "\"location\":\"Synthetic District\"}"))
            .andExpect(jsonPath("$.id").isNumber())
            .andReturn();

    Map<String, Object> response =
        objectMapper.readValue(result.getResponse().getContentAsString(), new TypeReference<>() {});
    assertThat(response).containsOnlyKeys("id", NAME_FIELD, LOCATION_FIELD);
    Number generatedId = (Number) Objects.requireNonNull(response.get("id"));
    assertThat(
            jdbcTemplate.queryForMap(
                "select id, name, location from stores where id = ?", generatedId.longValue()))
        .containsEntry(NAME_FIELD, "Synthetic East")
        .containsEntry(LOCATION_FIELD, "Synthetic District");
    assertThat(jdbcTemplate.queryForObject(STORE_COUNT_QUERY, Integer.class)).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "store-controller AC3, store-global AC3, store-dto AC4: malformed and invalid create bodies"
          + " return exact errors without inserting rows")
  void AC3_rejectsInvalidCreateBodiesWithoutPersistence() throws Exception {
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(EMPTY_NAME_ERROR));
    for (String whitespace : new String[] {"\t", "\u00a0", "\u2003", "\ufeff"}) {
      String whitespaceName =
          objectMapper.writeValueAsString(Map.of(NAME_FIELD, whitespace, LOCATION_FIELD, "Synthetic"));
      mockMvc
          .perform(post(STORE_PATH).contentType(JSON).content(whitespaceName))
          .andExpect(status().isBadRequest())
          .andExpect(content().json(EMPTY_NAME_ERROR));
    }
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .content("{\"name\":\"Synthetic Name\",\"location\":\" \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("{\"error\":\"location must be a non-empty string\"}"));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(MALFORMED_JSON_BODY));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content("[\"Synthetic\",\"District\"]"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(OBJECT_BODY_ERROR));

    String nulName =
        objectMapper.writeValueAsString(Map.of(NAME_FIELD, "\u0000", LOCATION_FIELD, "Synthetic"));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content(nulName))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("{\"error\":\"name must be a non-empty string\"}"));
    assertThat(jdbcTemplate.queryForObject(STORE_COUNT_QUERY, Integer.class)).isZero();
  }

  @Test
  @DisplayName(
      "store-controller AC3, store-global AC3: UTF JSON charsets and supported request encodings"
          + " are parsed while unsupported or malformed encodings return exact errors")
  void AC3_parsesSupportedCharsetsAndRequestEncodings() throws Exception {
    String body = "{\"name\":\"Synthetic Encoded\",\"location\":\"Synthetic Lab\"}";
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType("application/json; charset=UTF-8")
                .content(body.getBytes(StandardCharsets.UTF_8)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name").value("Synthetic Encoded"));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType("application/json; charset=UTF-16LE")
                .content(body.getBytes(StandardCharsets.UTF_16LE)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.location").value("Synthetic Lab"));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "identity")
                .content(body))
        .andExpect(status().isCreated());
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "gzip")
                .content(compressGzip(body)))
        .andExpect(status().isCreated());
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "deflate")
                .content(compressDeflate(body)))
        .andExpect(status().isCreated());

    mockMvc
        .perform(post(STORE_PATH).contentType("application/json; charset=ISO-8859-1").content(body))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    mockMvc
        .perform(
            post(STORE_PATH)
                .header("Content-Type", "application/json; charset=x-unknown")
                .content(body))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    mockMvc
        .perform(
            post(STORE_PATH).contentType(JSON).header(CONTENT_ENCODING_HEADER, "br").content(body))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "gzip")
                .content("not-gzip"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content(body + " []"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(MALFORMED_JSON_BODY));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content("null"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(MALFORMED_JSON_BODY));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content("true"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(MALFORMED_JSON_BODY));
    mockMvc
        .perform(post(STORE_PATH).content("{\"name\":\"Synthetic\",\"location\":\"Synthetic\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(OBJECT_BODY_ERROR));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header("Content-Length", "0")
                .content(""))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(EMPTY_NAME_ERROR));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header("Transfer-Encoding", "chunked")
                .content(""))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(EMPTY_NAME_ERROR));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(OBJECT_BODY_ERROR));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "")
                .content(body))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName(
      "store-controller AC3: wire, decoded, and inflated JSON size limits return the exact 413 body")
  void AC3_rejectsOversizedRequestBodies() throws Exception {
    String largeBody = "{\"name\":\"" + "x".repeat(102_400) + "\",\"location\":\"Synthetic Lab\"}";
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content(largeBody))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    mockMvc
        .perform(post(STORE_PATH).contentType(JSON).content(new byte[1024 * 1024 + 1]))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(content().json("{\"error\":\"Invalid request\"}"));
    mockMvc
        .perform(
            post(STORE_PATH)
                .contentType(JSON)
                .header(CONTENT_ENCODING_HEADER, "gzip")
                .content(compressGzip(largeBody)))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(content().json(INVALID_REQUEST_BODY));
    assertThat(jdbcTemplate.queryForObject(STORE_COUNT_QUERY, Integer.class)).isZero();
  }

  @Test
  @DisplayName(
      "store-controller AC4, store-service AC2, store-global AC1: malformed and unknown ids return"
          + " the exact not-found body")
  void AC4_returnsNotFoundForMalformedAndUnknownIds() throws Exception {
    mockMvc
        .perform(get(STORE_PATH + "/not-an-id"))
        .andExpect(status().isNotFound())
        .andExpect(content().json(NOT_FOUND_BODY));
    mockMvc
        .perform(get(STORE_PATH + MISSING_STORE_ID))
        .andExpect(status().isNotFound())
        .andExpect(content().json(NOT_FOUND_BODY));
    mockMvc
        .perform(
            put(STORE_PATH + "/not-an-id")
                .contentType(JSON)
                .content("{\"name\":\"Synthetic\",\"location\":\"Synthetic\"}"))
        .andExpect(status().isNotFound())
        .andExpect(content().json(NOT_FOUND_BODY));
    mockMvc
        .perform(delete(STORE_PATH + MISSING_STORE_ID))
        .andExpect(status().isNotFound())
        .andExpect(content().json(NOT_FOUND_BODY));
  }

  @Test
  @DisplayName(
      "store-controller AC5, store-service AC3, store-repository AC4, store-global AC2: a product"
          + " reference prevents deleting its store")
  void AC5_productForeignKeyPreventsStoreDeletion() throws Exception {
    long storeId = insertStore("Synthetic Main", "Synthetic Town");
    insertProduct(storeId, "Synthetic Pen", "SYN-PEN", null);

    mockMvc
        .perform(delete(STORE_PATH + "/" + storeId))
        .andExpect(status().isConflict())
        .andExpect(content().json("{\"error\":\"Store has products and cannot be deleted\"}"));
    assertThat(jdbcTemplate.queryForObject(STORE_COUNT_QUERY, Integer.class)).isEqualTo(1);
    assertThat(jdbcTemplate.queryForObject("select count(*) from products", Integer.class))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "store-controller AC6, store-repository AC4: deleting an unreferenced store returns empty"
          + " 204 and removes its row")
  void AC6_deletesUnreferencedStore() throws Exception {
    long storeId = insertStore("Synthetic Temporary", "Synthetic Place");

    mockMvc
        .perform(delete(STORE_PATH + "/" + storeId))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    assertThat(jdbcTemplate.queryForObject(STORE_COUNT_QUERY, Integer.class)).isZero();
  }

  @Test
  @DisplayName(
      "store-controller AC7, store-service AC5, product-repository AC1, AC2 and AC3, product-dto"
          + " AC1, AC2 and AC3, product-entity AC1, AC2 and AC3: products are scoped and ordered")
  void AC7_returnsOrderedProductsWithNullableFieldsAndEmptyLists() throws Exception {
    long storeId = insertStore("Synthetic Main", "Synthetic Town");
    long otherStoreId = insertStore("Synthetic Other", "Synthetic Village");
    long emptyStoreId = insertStore("Synthetic Empty", "Synthetic Harbor");
    long firstProductId = insertProduct(storeId, "Synthetic Pen", null, null);
    long secondProductId = insertProduct(storeId, "Synthetic Notebook", "SYN-NOTE", null);
    insertProduct(otherStoreId, "Synthetic Other Product", "SYN-OTHER", null);

    mockMvc
        .perform(get(STORE_PATH + "/" + storeId + "/products"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(firstProductId))
        .andExpect(jsonPath("$[0].storeId").value(storeId))
        .andExpect(jsonPath("$[0].name").value("Synthetic Pen"))
        .andExpect(jsonPath("$[0].priceCents").value(150))
        .andExpect(jsonPath("$[0].stock").value(10))
        .andExpect(jsonPath("$[0].sku").value(org.hamcrest.Matchers.nullValue()))
        .andExpect(jsonPath("$[0].categoryId").value(org.hamcrest.Matchers.nullValue()))
        .andExpect(jsonPath("$[0].reorderLevel").value(0))
        .andExpect(jsonPath("$[1].id").value(secondProductId))
        .andExpect(jsonPath("$[1].name").value("Synthetic Notebook"))
        .andExpect(jsonPath("$[1].sku").value("SYN-NOTE"))
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(
            content()
                .json(
                    "[{\"id\":"
                        + firstProductId
                        + ",\"storeId\":"
                        + storeId
                        + ",\"name\":\"Synthetic Pen\",\"priceCents\":150,\"stock\":10,\"sku\":null,"
                        + "\"categoryId\":null,\"reorderLevel\":0},{\"id\":"
                        + secondProductId
                        + ",\"storeId\":"
                        + storeId
                        + ",\"name\":\"Synthetic Notebook\",\"priceCents\":150,\"stock\":10,"
                        + "\"sku\":\"SYN-NOTE\",\"categoryId\":null,\"reorderLevel\":0}]"));
    mockMvc
        .perform(get(STORE_PATH + "/" + emptyStoreId + "/products"))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));
    mockMvc
        .perform(get(STORE_PATH + "/" + otherStoreId + "/products"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("Synthetic Other Product"));
  }

  @Test
  @DisplayName(
      "store-controller AC2, AC3, store-service AC4, store-repository AC3, store-dto AC1 and AC3:"
          + " update persists accepted fields and invalid fields do not change the row")
  void AC8_updatesStoreAndRejectsInvalidUpdateWithoutMutation() throws Exception {
    long storeId = insertStore("Synthetic Original", "Synthetic Old Location");

    mockMvc
        .perform(
            put(STORE_PATH + "/" + storeId)
                .contentType(JSON)
                .content(
                    "{\"name\":\"Synthetic Updated\",\"location\":\"Synthetic New Location\","
                        + "\"id\":900,\"ignored\":\"Synthetic ignored\"}"))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    "{\"id\":"
                        + storeId
                        + ",\"name\":\"Synthetic Updated\","
                        + "\"location\":\"Synthetic New Location\"}"));

    mockMvc
        .perform(
            put(STORE_PATH + "/" + storeId)
                .contentType(JSON)
                .content("{\"name\":\"Synthetic Invalid\",\"location\":\" \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("{\"error\":\"location must be a non-empty string\"}"));
    assertThat(jdbcTemplate.queryForMap("select name, location from stores where id = ?", storeId))
        .containsEntry(NAME_FIELD, "Synthetic Updated")
        .containsEntry(LOCATION_FIELD, "Synthetic New Location");
  }

  @Test
  @DisplayName(
      "store-controller AC3 and AC4, store-global AC3: PUT parses JSON before lookup but defers"
          + " non-JSON body validation until after lookup")
  void AC9_preservesUpdateBodyParsingAndLookupPrecedence() throws Exception {
    long storeId = insertStore("Synthetic Existing", "Synthetic Location");

    mockMvc
        .perform(put(STORE_PATH + MISSING_STORE_ID).contentType(JSON).content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(MALFORMED_JSON_BODY));
    mockMvc
        .perform(
            put(STORE_PATH + MISSING_STORE_ID)
                .contentType(JSON)
                .content("{\"name\":\"Synthetic\",\"location\":\"Synthetic\"}"))
        .andExpect(status().isNotFound())
        .andExpect(content().json("{\"error\":\"Not found\"}"));
    mockMvc
        .perform(
            put(STORE_PATH + MISSING_STORE_ID)
                .contentType("text/plain")
                .content("Synthetic non-JSON body"))
        .andExpect(status().isNotFound())
        .andExpect(content().json(NOT_FOUND_BODY));
    mockMvc
        .perform(
            put(STORE_PATH + "/" + storeId)
                .contentType("text/plain")
                .content("Synthetic non-JSON body"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(OBJECT_BODY_ERROR));
  }

  @Test
  @DisplayName("store-global AC4: unknown routes return the exact route-not-found error")
  void AC10_returnsExactErrorForUnknownRoute() throws Exception {
    mockMvc
        .perform(get("/synthetic-unknown-route"))
        .andExpect(status().isNotFound())
        .andExpect(content().json("{\"error\":\"Route not found\"}"));
  }

  @Test
  @DisplayName("store-global AC5: unexpected database failures return the generic server error")
  void AC11_returnsGenericErrorForUnexpectedDatabaseFailure() throws Exception {
    jdbcTemplate.execute("alter table stores rename to stores_temporarily_unavailable");
    try {
      mockMvc
          .perform(get(STORE_PATH))
          .andExpect(status().isInternalServerError())
          .andExpect(content().json("{\"error\":\"Internal server error\"}"));
    } finally {
      jdbcTemplate.execute("alter table stores_temporarily_unavailable rename to stores");
    }
  }

  private long insertStore(String name, String location) {
    Long id =
        jdbcTemplate.queryForObject(
            "insert into stores (name, location) values (?, ?) returning id",
            Long.class,
            name,
            location);
    return Objects.requireNonNull(id);
  }

  private long insertProduct(
      long storeId, String name, @Nullable String sku, @Nullable Long categoryId) {
    Long id =
        jdbcTemplate.queryForObject(
            "insert into products (store_id, name, price_cents, stock, sku, category_id) "
                + "values (?, ?, 150, 10, ?, ?) returning id",
            Long.class,
            storeId,
            name,
            sku,
            categoryId);
    return Objects.requireNonNull(id);
  }

  private static byte[] compressGzip(String value) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(output)) {
      gzip.write(value.getBytes(StandardCharsets.UTF_8));
    }
    return output.toByteArray();
  }

  private static byte[] compressDeflate(String value) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (DeflaterOutputStream deflate = new DeflaterOutputStream(output)) {
      deflate.write(value.getBytes(StandardCharsets.UTF_8));
    }
    return output.toByteArray();
  }
}
