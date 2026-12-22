package com.example.store.web;

import com.example.store.dto.ProductResponse;
import com.example.store.dto.StoreRequest;
import com.example.store.dto.StoreResponse;
import com.example.store.service.StoreService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stores")
public class StoreController {
  private static final String ERROR_KEY = "error";
  private static final String INVALID_REQUEST = "Invalid request";
  private static final String OBJECT_BODY_ERROR = "Request body must be a JSON object";
  private static final int MAX_JSON_BODY_BYTES = 100 * 1024;
  private static final int MAX_WIRE_BODY_BYTES = 1024 * 1024;

  private final StoreService storeService;
  private final ObjectMapper objectMapper;

  public StoreController(StoreService storeService, ObjectMapper objectMapper) {
    this.storeService = storeService;
    this.objectMapper = objectMapper;
  }

  @GetMapping({"", "/"})
  public List<StoreResponse> list() {
    return storeService.list();
  }

  @PostMapping({"", "/"})
  public ResponseEntity<?> create(HttpServletRequest request) {
    ParsedBody parsed = parseBody(request);
    @Nullable ResponseEntity<Map<String, String>> failure = parsed.failure();
    if (failure != null) {
      return failure;
    }
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(storeService.create(toRequest(parsed.body())));
  }

  @GetMapping("/{id}")
  public StoreResponse get(@PathVariable String id) {
    return storeService.get(id);
  }

  @PutMapping("/{id}")
  public ResponseEntity<?> update(@PathVariable String id, HttpServletRequest request) {
    ParsedBody parsed = parseBody(request);
    @Nullable ResponseEntity<Map<String, String>> failure = parsed.failure();
    if (failure != null) {
      return failure;
    }
    storeService.ensureExists(id);
    return ResponseEntity.ok(storeService.update(id, toRequest(parsed.body())));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable String id) {
    storeService.delete(id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{id}/products")
  public List<ProductResponse> products(@PathVariable String id) {
    return storeService.getProducts(id);
  }

  private StoreRequest toRequest(@Nullable JsonNode body) {
    if (body == null || !body.isObject()) {
      throw new IllegalArgumentException(OBJECT_BODY_ERROR);
    }
    return new StoreRequest(stringField(body, "name"), stringField(body, "location"));
  }

  private ParsedBody parseBody(HttpServletRequest request) {
    @Nullable String contentType = request.getHeader("Content-Type");
    @Nullable String contentEncoding = request.getHeader("Content-Encoding");
    @Nullable String contentLength = request.getHeader("Content-Length");
    @Nullable String transferEncoding = request.getHeader("Transfer-Encoding");
    if (contentType == null || !isJsonContentType(contentType)) {
      return ParsedBody.body(null);
    }
    final Charset charset;
    try {
      charset = jsonCharset(contentType);
    } catch (IllegalArgumentException exception) {
      return ParsedBody.failure(HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST);
    }
    if (!isSupportedContentEncoding(contentEncoding)) {
      return ParsedBody.failure(HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST);
    }
    byte[] requestBody;
    try {
      requestBody = request.getInputStream().readNBytes(MAX_WIRE_BODY_BYTES + 1);
    } catch (IOException exception) {
      return ParsedBody.failure(HttpStatus.BAD_REQUEST, INVALID_REQUEST);
    }
    if (requestBody.length > MAX_WIRE_BODY_BYTES) {
      return ParsedBody.failure(HttpStatus.PAYLOAD_TOO_LARGE, INVALID_REQUEST);
    }
    if (requestBody.length == 0 && contentLength == null && transferEncoding == null) {
      return ParsedBody.body(null);
    }
    if (contentEncoding != null
        && !contentEncoding.isBlank()
        && !"identity".equals(contentEncoding.trim().toLowerCase(Locale.ROOT))) {
      try {
        requestBody = inflate(requestBody, contentEncoding.trim().toLowerCase(Locale.ROOT));
      } catch (IOException exception) {
        return ParsedBody.failure(HttpStatus.BAD_REQUEST, INVALID_REQUEST);
      }
    }
    if (requestBody.length > MAX_JSON_BODY_BYTES) {
      return ParsedBody.failure(HttpStatus.PAYLOAD_TOO_LARGE, INVALID_REQUEST);
    }
    if (requestBody.length == 0) {
      return ParsedBody.body(objectMapper.createObjectNode());
    }
    final JsonNode json;
    try {
      json =
          objectMapper
              .reader()
              .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
              .readTree(new String(requestBody, charset));
    } catch (JsonProcessingException exception) {
      return ParsedBody.failure(HttpStatus.BAD_REQUEST, "Malformed JSON");
    }
    if (json == null || json.isNull() || (!json.isObject() && !json.isArray())) {
      return ParsedBody.failure(HttpStatus.BAD_REQUEST, "Malformed JSON");
    }
    return ParsedBody.body(json);
  }

  private static boolean isJsonContentType(String contentType) {
    int parameterSeparator = contentType.indexOf(';');
    String mediaType =
        parameterSeparator < 0
            ? contentType.trim()
            : contentType.substring(0, parameterSeparator).trim();
    return MediaType.APPLICATION_JSON_VALUE.equalsIgnoreCase(mediaType);
  }

  private static Charset jsonCharset(String contentType) {
    @Nullable Charset declaredCharset = MediaType.parseMediaType(contentType).getCharset();
    Charset charset = declaredCharset == null ? StandardCharsets.UTF_8 : declaredCharset;
    if (!charset.name().toUpperCase(Locale.ROOT).startsWith("UTF-")) {
      throw new IllegalArgumentException(INVALID_REQUEST);
    }
    return charset;
  }

  private static boolean isSupportedContentEncoding(@Nullable String contentEncoding) {
    if (contentEncoding == null || contentEncoding.isBlank()) {
      return true;
    }
    String normalizedEncoding = contentEncoding.trim().toLowerCase(Locale.ROOT);
    return "identity".equals(normalizedEncoding)
        || "gzip".equals(normalizedEncoding)
        || "deflate".equals(normalizedEncoding);
  }

  private static byte[] inflate(byte[] body, String contentEncoding) throws IOException {
    InputStream input =
        "gzip".equals(contentEncoding)
            ? new GZIPInputStream(new ByteArrayInputStream(body))
            : new InflaterInputStream(new ByteArrayInputStream(body));
    try (input) {
      return input.readNBytes(MAX_JSON_BODY_BYTES + 1);
    }
  }

  private static ResponseEntity<Map<String, String>> errorResponse(
      HttpStatus status, String error) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of(ERROR_KEY, error));
  }

  private static @Nullable String stringField(JsonNode body, String field) {
    @Nullable JsonNode value = body.get(field);
    return value != null && value.isTextual() ? value.asText() : null;
  }

  private record ParsedBody(
      @Nullable JsonNode body, @Nullable ResponseEntity<Map<String, String>> failure) {
    private static ParsedBody body(@Nullable JsonNode body) {
      return new ParsedBody(body, null);
    }

    private static ParsedBody failure(HttpStatus status, String message) {
      return new ParsedBody(null, errorResponse(status, message));
    }
  }
}
