package com.example.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.store.service.CategoryService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Category acceptance coverage against an isolated PostgreSQL schema. When the quality runner
 * supplies TEST_JDBC_URL, only a newly created schema in that target scratch database is used.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CategoryAcceptanceIT {
  private static final String SCHEMA = "quality_issue9";
  private static final String CATEGORY_PATH = "/categories";
  private static final String JSON_CONTENT_TYPE = "application/json";
  private static final String CATEGORY_NAME_PREFIX = "{\"name\":\"";
  private static final String CATEGORY_JSON_SUFFIX = "\"}";
  private static final String CONTENT_ENCODING_HEADER = "Content-Encoding";
  private static final String TRANSFER_ENCODING_HEADER = "Transfer-Encoding";
  private static final String CHUNKED_ENCODING = "chunked";
  private static final String UTF8_JSON_CONTENT_TYPE = "application/json; charset=UTF-8";
  private static final String ERROR_JSON_PATH = "$.error";
  private static final String CATEGORY_NAME_JSON_PATH = "$.name";
  private static final String ERROR_KEY = "error";
  private static final String OBJECT_BODY_ERROR = "Request body must be a JSON object";
  private static final String MALFORMED_JSON_ERROR = "Malformed JSON";
  private static final String INVALID_REQUEST_ERROR = "Invalid request";
  private static final String EMPTY_NAME_ERROR = "name must be a non-empty string";
  private static final String WHITESPACE_ONLY_JSON_BODY = " ";
  private static final String GZIP_ENCODING = "gzip";
  private static final String DEFLATE_ENCODING = "deflate";
  private static final String UTF16LE_JSON_CONTENT_TYPE = "application/json; charset=UTF-16LE";
  private static final int MAX_JSON_BODY_BYTES = 100 * 1024;
  private static final int MAX_WIRE_BODY_BYTES = 1024 * 1024;
  private static final String NOT_FOUND_ERROR = "Not found";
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
  @Autowired private CategoryService categoryService;
  @Autowired private HikariDataSource dataSource;
  @Autowired private EntityManager entityManager;

  private static String configureDatabase() {
    if (!SCRATCH_DATABASE) {
      POSTGRES.start();
      return POSTGRES.getJdbcUrl();
    }

    try (Connection connection =
            DriverManager.getConnection(TEST_URL, TEST_USERNAME, TEST_PASSWORD);
        Statement statement = connection.createStatement()) {
      statement.execute("drop schema if exists quality_issue9 cascade");
      statement.execute("create schema quality_issue9");
    } catch (SQLException exception) {
      throw new ExceptionInInitializerError("Could not create the isolated target test schema");
    }

    String isolatedUrl =
        TEST_URL + (TEST_URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA;
    try (Connection connection =
        DriverManager.getConnection(isolatedUrl, TEST_USERNAME, TEST_PASSWORD)) {
      ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema/001-schema.sql"));
    } catch (SQLException exception) {
      throw new ExceptionInInitializerError("Could not initialize the isolated target test schema");
    }
    return isolatedUrl;
  }

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("TEST_JDBC_URL", () -> ISOLATED_URL);
    registry.add("spring.datasource.username", CategoryAcceptanceIT::username);
    registry.add("spring.datasource.password", CategoryAcceptanceIT::password);
  }

  private static String username() {
    return SCRATCH_DATABASE ? TEST_USERNAME : POSTGRES.getUsername();
  }

  private static String password() {
    return SCRATCH_DATABASE ? TEST_PASSWORD : POSTGRES.getPassword();
  }

  @AfterAll
  void closeDatabase() throws SQLException {
    dataSource.close();
    if (SCRATCH_DATABASE) {
      try (Connection connection =
              DriverManager.getConnection(TEST_URL, TEST_USERNAME, TEST_PASSWORD);
          Statement statement = connection.createStatement()) {
        statement.execute("drop schema if exists quality_issue9 cascade");
      }
    } else {
      POSTGRES.stop();
    }
  }

  @Test
  @Transactional
  @Order(1)
  @DisplayName(
      "categories.service AC1: categories.controller AC1: an empty database returns an empty category list")
  void AC1_emptyDatabaseReturnsEmptyCategoryList() throws Exception {
    mockMvc.perform(get(CATEGORY_PATH)).andExpect(status().isOk()).andExpect(content().json("[]"));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.entity AC1, AC2, AC3: generated id, unique name and persisted values follow the"
          + " existing table contract; categories.repository AC2: insertion returns the stored row;"
          + " categories.response-dto AC1, AC3: response retains the inserted id and name")
  void AC1_persistedCategoryUsesGeneratedIdentityAndUniqueName() throws Exception {
    String name = uniqueName();
    MvcResult result =
        mockMvc
            .perform(
                post(CATEGORY_PATH)
                    .contentType(JSON_CONTENT_TYPE)
                    .content(CATEGORY_NAME_PREFIX + name + "\",\"ignored\":\"not inserted\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name))
            .andReturn();

    Map<String, Object> response =
        objectMapper.readValue(result.getResponse().getContentAsString(), new TypeReference<>() {});
    Number id = (Number) response.get("id");
    assertThat(
            jdbcTemplate.queryForObject(
                "select name from categories where id = ?", String.class, id))
        .isEqualTo(name);

    String identity =
        jdbcTemplate.queryForObject(
            "select attidentity from pg_attribute where attrelid = 'categories'::regclass "
                + "and attname = 'id'",
            String.class);
    Integer uniqueConstraint =
        jdbcTemplate.queryForObject(
            "select count(*) from pg_constraint where conrelid = 'categories'::regclass "
                + "and conname = 'categories_name_key' and contype = 'u'",
            Integer.class);
    assertThat(identity).isEqualTo("a");
    assertThat(uniqueConstraint).isEqualTo(1);
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.repository AC1: lists are ordered by id; categories.response-dto AC2: list rows"
          + " preserve ids and names")
  void AC1_categoryListIsOrderedByGeneratedId() throws Exception {
    createCategory(uniqueName());
    createCategory(uniqueName());

    MvcResult result = mockMvc.perform(get(CATEGORY_PATH)).andExpect(status().isOk()).andReturn();
    List<Map<String, Object>> rows =
        objectMapper.readValue(result.getResponse().getContentAsString(), new TypeReference<>() {});
    List<Long> ids =
        rows.stream()
            .map(row -> ((Number) Objects.requireNonNull(row.get("id"))).longValue())
            .toList();

    assertThat(ids).isSorted();
    assertThat(rows).allSatisfy(row -> assertThat(row).containsKeys("id", "name"));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.create-request-dto AC1, AC4: valid names insert only requested category fields;"
          + " categories.service AC2: categories.controller AC2: response is HTTP 201")
  void AC1_validNameCreatesCategoryAndIgnoresAdditionalFields() throws Exception {
    String name = uniqueName();
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .content(CATEGORY_NAME_PREFIX + name + "\",\"unexpected\":\"ignored\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name))
        .andExpect(jsonPath("$.id").isNumber());
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.create-request-dto AC2: missing or blank names fail validation;"
          + " categories.controller AC3: categories.global AC2: the non-empty-string error is returned")
  void AC2_missingOrBlankNameReturnsValidationError() throws Exception {
    assertValidationError(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("{}"));
    assertValidationError(
        post(CATEGORY_PATH)
            .contentType(JSON_CONTENT_TYPE)
            .content(CATEGORY_NAME_PREFIX + "  " + CATEGORY_JSON_SUFFIX));
    assertValidationError(
        post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("{\"name\":42}"));
    assertValidationError(
        post(CATEGORY_PATH)
            .contentType(JSON_CONTENT_TYPE)
            .content(CATEGORY_NAME_PREFIX + "\\u0000" + CATEGORY_JSON_SUFFIX));
  }

  @Test
  @Transactional
  @DisplayName("Additional service validation: names containing a NUL character are rejected")
  void rejectsNulCharacterInCategoryName() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> categoryService.create("invalid" + '\0' + "name"));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.create-request-dto AC3: non-object JSON is rejected;"
          + " categories.controller AC3: request returns 400 with the JSON-object validation error")
  void AC3_nonObjectJsonReturnsObjectValidationError() throws Exception {
    mockMvc
        .perform(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("[]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(OBJECT_BODY_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.global AC1: malformed JSON returns the malformed-body error;"
          + " categories.controller AC3: request returns 400")
  void AC1_malformedJsonReturnsMalformedBodyError() throws Exception {
    mockMvc
        .perform(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("{bad"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(MALFORMED_JSON_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: whitespace-only JSON body is malformed")
  void review_whitespaceOnlyJsonBodyReturnsMalformedJsonError() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content(WHITESPACE_ONLY_JSON_BODY))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(MALFORMED_JSON_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.repository AC4: duplicate insert preserves the unique conflict;"
          + " categories.service AC3: categories.global AC3: request returns the category conflict response")
  void AC4_duplicateNameReturnsConflict() throws Exception {
    String name = uniqueName();
    createCategory(name);
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .content(CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_JSON_PATH).value("Category already exists"));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.service AC4: malformed and missing ids are not found;"
          + " categories.controller AC4: response is 404 Not found")
  void AC4_malformedOrMissingIdReturnsNotFound() throws Exception {
    mockMvc
        .perform(delete("/categories/not-an-id"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(NOT_FOUND_ERROR));
    mockMvc
        .perform(delete("/categories/999999999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(NOT_FOUND_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.service review: signed and overlong ids remain 404; exact category id regex is enforced")
  void review_signedAndOverlongCategoryIdsReturnNotFound() throws Exception {
    mockMvc
        .perform(delete("/categories/+1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(NOT_FOUND_ERROR));
    mockMvc
        .perform(delete("/categories/-1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(NOT_FOUND_ERROR));
    mockMvc
        .perform(delete("/categories/1234567890123456"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(NOT_FOUND_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.global review: literal JSON null is rejected by the strict JSON parser")
  void review_literalJsonNullReturnsMalformedJsonError() throws Exception {
    mockMvc
        .perform(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("null"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(MALFORMED_JSON_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: JSON primitives retain the malformed-body response")
  void review_jsonPrimitiveReturnsMalformedJsonError() throws Exception {
    mockMvc
        .perform(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE).content("true"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(MALFORMED_JSON_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: empty JSON body reaches category name validation")
  void review_emptyJsonBodyReturnsNameValidationError() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header("Content-Length", "0")
                .content(""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(EMPTY_NAME_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: empty chunked JSON is a framed empty body")
  void review_emptyChunkedJsonReturnsNameValidationError() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(TRANSFER_ENCODING_HEADER, CHUNKED_ENCODING)
                .content(""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(EMPTY_NAME_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: a body-less JSON POST returns the object-body error")
  void review_bodylessJsonPostReturnsObjectBodyError() throws Exception {
    mockMvc
        .perform(post(CATEGORY_PATH).contentType(JSON_CONTENT_TYPE))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(OBJECT_BODY_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: a non-UTF JSON charset is rejected with HTTP 415")
  void review_nonUtfJsonCharsetReturnsUnsupportedMediaType() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH).contentType("application/json; charset=ISO-8859-1").content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: an unsupported charset returns HTTP 415")
  void review_unknownJsonCharsetReturnsUnsupportedMediaType() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .header("Content-Type", "application/json; charset=x-unknown")
                .content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: UTF-8 JSON charset remains accepted")
  void review_utf8JsonCharsetIsAccepted() throws Exception {
    String name = uniqueName();
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(UTF8_JSON_CONTENT_TYPE)
                .content(CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: UTF-16LE JSON is decoded using its declared charset")
  void review_utf16LeJsonCharsetIsDecoded() throws Exception {
    String name = uniqueName();
    byte[] requestBody =
        (CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX).getBytes(StandardCharsets.UTF_16LE);

    mockMvc
        .perform(post(CATEGORY_PATH).contentType(UTF16LE_JSON_CONTENT_TYPE).content(requestBody))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: gzip-encoded JSON is inflated before parsing")
  void review_gzipJsonPostIsInflated() throws Exception {
    assertCompressedCategoryCreated(GZIP_ENCODING);
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: deflate-encoded JSON is inflated before parsing")
  void review_deflateJsonPostIsInflated() throws Exception {
    assertCompressedCategoryCreated(DEFLATE_ENCODING);
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: identity content encoding leaves JSON unchanged")
  void review_identityContentEncodingParsesJson() throws Exception {
    String name = uniqueName();
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, "identity")
                .content(CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: a blank content encoding leaves JSON unchanged")
  void review_blankContentEncodingParsesJson() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, "")
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(EMPTY_NAME_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: Brotli is unavailable without an added dependency")
  void review_brotliContentEncodingIsRejected() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, "br")
                .content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.controller review: invalid gzip returns the source invalid-request error")
  void review_invalidGzipReturnsInvalidRequest() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, GZIP_ENCODING)
                .content("not-gzip"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: inflated JSON remains within the source body limit")
  void review_oversizedInflatedJsonReturnsPayloadTooLarge() throws Exception {
    byte[] compressed = compress(GZIP_ENCODING, " ".repeat(MAX_JSON_BODY_BYTES + 1));
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, GZIP_ENCODING)
                .content(compressed))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.controller review: gzip wire bytes may exceed the limit when decoded JSON fits")
  void review_gzipWireSizeAboveLimitWithDecodedBodyWithinLimitIsAccepted() throws Exception {
    String name = uniqueName();
    int paddingLength =
        MAX_JSON_BODY_BYTES
            - CATEGORY_NAME_PREFIX.length()
            - CATEGORY_JSON_SUFFIX.length()
            - name.length();
    String expectedName = name + "x".repeat(paddingLength);
    String json = CATEGORY_NAME_PREFIX + expectedName + CATEGORY_JSON_SUFFIX;
    byte[] decoded = json.getBytes(StandardCharsets.UTF_8);
    byte[] compressed = compressWithoutCompression(json);

    assertThat(decoded).hasSize(MAX_JSON_BODY_BYTES);
    assertThat(compressed.length)
        .isGreaterThan(decoded.length)
        .isLessThan(MAX_JSON_BODY_BYTES + 64);
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, GZIP_ENCODING)
                .content(compressed))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(expectedName));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: the safe wire cap rejects oversized transport input")
  void review_wireBodyAboveSafeCapReturnsPayloadTooLarge() throws Exception {
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .content(new byte[MAX_WIRE_BODY_BYTES + 1]))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(INVALID_REQUEST_ERROR));
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.controller review: non-JSON media types use the object-body validation response")
  void review_nonJsonContentTypesReturnObjectBodyError() throws Exception {
    assertObjectBodyError(post(CATEGORY_PATH).content("{}"));
    assertObjectBodyError(post(CATEGORY_PATH).contentType("text/plain").content("{}"));
    assertObjectBodyError(
        post(CATEGORY_PATH).contentType("application/x-www-form-urlencoded").content("name=x"));
    assertObjectBodyError(
        post(CATEGORY_PATH).contentType("multipart/form-data").content("malformed multipart"));
  }

  @Test
  @Transactional
  @DisplayName("categories.controller review: Express trailing-slash behavior is preserved")
  void review_categoryTrailingSlashRoutesAreAccepted() throws Exception {
    mockMvc.perform(get("/categories/")).andExpect(status().isOk());
    String name = uniqueName();
    mockMvc
        .perform(
            post("/categories/")
                .contentType(JSON_CONTENT_TYPE)
                .content(CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX))
        .andExpect(status().isCreated());
    long id =
        Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "select id from categories where name = ?", Long.class, name));
    mockMvc.perform(delete("/categories/{id}/", id)).andExpect(status().isNoContent());
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.repository AC3: deleting an unused category removes its row;"
          + " categories.controller AC5: response is 204 with no body")
  void AC3_deleteUnusedCategoryRemovesItsRow() throws Exception {
    long id = createCategory(uniqueName());
    mockMvc
        .perform(delete("/categories/{id}", id))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    entityManager.flush();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from categories where id = ?", Integer.class, id))
        .isZero();
  }

  @Test
  @Order(100)
  @DisplayName(
      "categories.repository AC5: foreign-key violation is preserved;"
          + " categories.service AC5: categories.controller AC6: delete returns the in-use conflict")
  void AC5_deleteReferencedCategoryReturnsConflict() throws Exception {
    long categoryId = createCategory(uniqueName());
    long storeId =
        Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "insert into stores(name, location) values (?, ?) returning id",
                Long.class,
                uniqueName(),
                "Quality test"));
    jdbcTemplate.update(
        "insert into products(store_id, name, price_cents, stock, sku, category_id) "
            + "values (?, ?, 125, 3, ?, ?)",
        storeId,
        uniqueName(),
        "quality-" + UUID.randomUUID(),
        categoryId);

    mockMvc
        .perform(delete("/categories/{id}", categoryId))
        .andExpect(status().isConflict())
        .andExpect(jsonPath(ERROR_JSON_PATH).value("Category is in use and cannot be deleted"));
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from categories where id = ?", Integer.class, categoryId))
        .isEqualTo(1);
  }

  @Test
  @Transactional
  @DisplayName(
      "categories.global AC5: an unknown category route returns the shared route-not-found response")
  void AC5_unknownCategoryRouteReturnsRouteNotFound() throws Exception {
    mockMvc
        .perform(get("/categories/unknown-floor"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath(ERROR_JSON_PATH).value("Route not found"));
  }

  @Test
  @DisplayName("categories.global AC4: an unmapped client error uses the invalid-request response")
  void AC4_unmappedClientErrorUsesInvalidRequestResponse() {
    Map<String, String> response =
        new com.example.store.web.CategoryExceptionHandler()
            .missingParameter(
                new org.springframework.web.bind.MissingServletRequestParameterException(
                    "field", "String"))
            .getBody();
    assertThat(response).containsEntry(ERROR_KEY, "Invalid request");
  }

  @Test
  @DisplayName(
      "categories.global AC6: unexpected errors return the generic internal-server-error response")
  void AC6_unexpectedErrorUsesGenericResponse() {
    var response =
        new com.example.store.web.CategoryExceptionHandler()
            .unexpected(new IllegalStateException("internal detail"));
    assertThat(response.getStatusCode().value()).isEqualTo(500);
    assertThat(response.getBody()).containsEntry(ERROR_KEY, "Internal server error");
  }

  @Test
  @DisplayName(
      "categories.global review: unreadable request errors retain their source classifications")
  void review_unreadableRequestErrorsRetainSourceClassifications() throws Exception {
    var handler = new com.example.store.web.CategoryExceptionHandler();
    IOException mismatchedInput = mismatchedInputCause();
    var objectError =
        handler.unreadable(
            new HttpMessageNotReadableException(
                "cannot read", mismatchedInput, new MockHttpInputMessage(new byte[0])));
    assertThat(objectError.getBody()).containsEntry(ERROR_KEY, OBJECT_BODY_ERROR);

    var nullMessage =
        new HttpMessageNotReadableException(
            "placeholder",
            new IllegalStateException("cause"),
            new MockHttpInputMessage(new byte[0])) {
          @Override
          @org.jspecify.annotations.Nullable
          public String getMessage() {
            return null;
          }
        };
    var nullMessageError = handler.unreadable(nullMessage);
    assertThat(nullMessageError.getBody()).containsEntry(ERROR_KEY, MALFORMED_JSON_ERROR);

    var nullTokenError =
        handler.unreadable(
            new HttpMessageNotReadableException(
                "null token",
                new IllegalStateException("cause"),
                new MockHttpInputMessage(new byte[0])));
    assertThat(nullTokenError.getBody()).containsEntry(ERROR_KEY, OBJECT_BODY_ERROR);

    var malformedError =
        handler.unreadable(
            new HttpMessageNotReadableException(
                "parse failure",
                new IllegalStateException("cause"),
                new MockHttpInputMessage(new byte[0])));
    assertThat(malformedError.getBody()).containsEntry(ERROR_KEY, MALFORMED_JSON_ERROR);
  }

  @Test
  @DisplayName(
      "categories.global review: route and multipart exceptions retain their response mapping")
  void review_routeAndMultipartExceptionsRetainResponseMappings() {
    var handler = new com.example.store.web.CategoryExceptionHandler();
    var routeError =
        handler.routeNotFound(new NoResourceFoundException(HttpMethod.GET, "/unmapped"));
    assertThat(routeError.getBody()).containsEntry(ERROR_KEY, "Route not found");

    var multipartError = handler.malformedMultipart(new MultipartException("malformed boundary"));
    assertThat(multipartError.getStatusCode().value()).isEqualTo(400);
    assertThat(multipartError.getBody()).containsEntry(ERROR_KEY, OBJECT_BODY_ERROR);
  }

  private IOException mismatchedInputCause() throws IOException {
    try {
      objectMapper.readValue("[]", com.example.store.dto.CreateCategoryRequest.class);
    } catch (IOException exception) {
      assertThat(exception).isInstanceOf(MismatchedInputException.class);
      return exception;
    }
    throw new AssertionError("Expected Jackson to reject an array as a request record");
  }

  private long createCategory(String name) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post(CATEGORY_PATH)
                    .contentType(JSON_CONTENT_TYPE)
                    .content(CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX))
            .andExpect(status().isCreated())
            .andReturn();
    Map<String, Object> response =
        objectMapper.readValue(result.getResponse().getContentAsString(), new TypeReference<>() {});
    return ((Number) Objects.requireNonNull(response.get("id"))).longValue();
  }

  private void assertValidationError(MockHttpServletRequestBuilder request) throws Exception {
    mockMvc
        .perform(request)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value("name must be a non-empty string"));
  }

  private void assertObjectBodyError(MockHttpServletRequestBuilder request) throws Exception {
    mockMvc
        .perform(request)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath(ERROR_JSON_PATH).value(OBJECT_BODY_ERROR));
  }

  private void assertCompressedCategoryCreated(String contentEncoding) throws Exception {
    String name = uniqueName();
    String requestBody = CATEGORY_NAME_PREFIX + name + CATEGORY_JSON_SUFFIX;
    mockMvc
        .perform(
            post(CATEGORY_PATH)
                .contentType(JSON_CONTENT_TYPE)
                .header(CONTENT_ENCODING_HEADER, contentEncoding)
                .content(compress(contentEncoding, requestBody)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath(CATEGORY_NAME_JSON_PATH).value(name));
  }

  private byte[] compress(String contentEncoding, String value) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    OutputStream compressor =
        GZIP_ENCODING.equals(contentEncoding)
            ? new GZIPOutputStream(bytes)
            : new DeflaterOutputStream(bytes);
    try (compressor) {
      compressor.write(value.getBytes(StandardCharsets.UTF_8));
    }
    return bytes.toByteArray();
  }

  private byte[] compressWithoutCompression(String value) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    GZIPOutputStream compressor =
        new GZIPOutputStream(bytes) {
          {
            def.setLevel(Deflater.NO_COMPRESSION);
          }
        };
    try (compressor) {
      compressor.write(value.getBytes(StandardCharsets.UTF_8));
    }
    return bytes.toByteArray();
  }

  private String uniqueName() {
    return "QUALITY_CATEGORY_" + UUID.randomUUID();
  }
}
