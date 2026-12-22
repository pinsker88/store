package com.example.store.web;

import com.example.store.dto.CategoryResponse;
import com.example.store.service.CategoryService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/categories")
public class CategoryController {
  private static final String ERROR_KEY = "error";
  private static final String INVALID_REQUEST = "Invalid request";
  private static final String OBJECT_BODY_ERROR = "Request body must be a JSON object";
  private static final int MAX_JSON_BODY_BYTES = 100 * 1024;
  // The source has no wire cap; the target bounds compressed transport input separately at 1 MiB.
  private static final int MAX_WIRE_BODY_BYTES = 1024 * 1024;

  private final CategoryService categoryService;
  private final ObjectMapper objectMapper;

  public CategoryController(CategoryService categoryService, ObjectMapper objectMapper) {
    this.categoryService = categoryService;
    this.objectMapper = objectMapper;
  }

  @GetMapping({"", "/"})
  public List<CategoryResponse> list() {
    return categoryService.list();
  }

  @PostMapping({"", "/"})
  public ResponseEntity<?> create(HttpServletRequest request) {
    @Nullable String contentType = request.getHeader("Content-Type");
    @Nullable String contentEncoding = request.getHeader("Content-Encoding");
    @Nullable String contentLength = request.getHeader("Content-Length");
    @Nullable String transferEncoding = request.getHeader("Transfer-Encoding");
    if (contentType == null || !isJsonContentType(contentType)) {
      throw new IllegalArgumentException(OBJECT_BODY_ERROR);
    }
    final Charset charset;
    try {
      charset = jsonCharset(contentType);
    } catch (IllegalArgumentException exception) {
      return unsupportedRequest();
    }
    if (!isSupportedContentEncoding(contentEncoding)) {
      return unsupportedRequest();
    }
    byte[] requestBody;
    try {
      requestBody = request.getInputStream().readNBytes(MAX_WIRE_BODY_BYTES + 1);
    } catch (IOException exception) {
      throw new IllegalArgumentException(INVALID_REQUEST);
    }
    if (requestBody.length > MAX_WIRE_BODY_BYTES) {
      return invalidRequest(HttpStatus.PAYLOAD_TOO_LARGE);
    }
    if (requestBody.length == 0 && contentLength == null && transferEncoding == null) {
      throw new IllegalArgumentException(OBJECT_BODY_ERROR);
    }
    if (contentEncoding != null
        && !contentEncoding.isBlank()
        && !"identity".equals(contentEncoding.trim().toLowerCase(Locale.ROOT))) {
      try {
        requestBody = inflate(requestBody, contentEncoding.trim().toLowerCase(Locale.ROOT));
      } catch (IOException exception) {
        throw new IllegalArgumentException(INVALID_REQUEST);
      }
    }
    if (requestBody.length > MAX_JSON_BODY_BYTES) {
      return invalidRequest(HttpStatus.PAYLOAD_TOO_LARGE);
    }
    Object nameValue = null;
    if (requestBody.length > 0) {
      final JsonNode json;
      try {
        json =
            objectMapper
                .reader()
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readTree(new String(requestBody, charset));
      } catch (JsonProcessingException exception) {
        throw new IllegalArgumentException("Malformed JSON");
      }
      if (json == null || json.isNull() || (!json.isObject() && !json.isArray())) {
        throw new IllegalArgumentException("Malformed JSON");
      }
      if (!json.isObject()) {
        throw new IllegalArgumentException(OBJECT_BODY_ERROR);
      }
      @Nullable JsonNode nameNode = json.get("name");
      if (nameNode != null && nameNode.isTextual()) {
        nameValue = nameNode.textValue();
      } else {
        nameValue = nameNode;
      }
    }
    CategoryResponse response = categoryService.create(nameValue);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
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

  private static ResponseEntity<Map<String, String>> unsupportedRequest() {
    return invalidRequest(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
  }

  private static ResponseEntity<Map<String, String>> invalidRequest(HttpStatus status) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of(ERROR_KEY, INVALID_REQUEST));
  }

  @DeleteMapping({"/{id}", "/{id}/"})
  public ResponseEntity<Void> delete(@PathVariable String id) {
    categoryService.delete(id);
    return ResponseEntity.noContent().build();
  }
}
