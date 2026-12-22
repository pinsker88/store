package com.example.store.web;

import com.example.store.service.CategoryConflictException;
import com.example.store.service.CategoryNotFoundException;
import com.example.store.service.StoreConflictException;
import com.example.store.service.StoreNotFoundException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class CategoryExceptionHandler {
  private static final String ROUTE_NOT_FOUND = "Route not found";
  private static final String ERROR_KEY = "error";
  private static final String NOT_FOUND = "Not found";

  @ExceptionHandler(CategoryNotFoundException.class)
  public ResponseEntity<Map<String, String>> notFound(CategoryNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR_KEY, NOT_FOUND));
  }

  @ExceptionHandler(StoreNotFoundException.class)
  public ResponseEntity<Map<String, String>> storeNotFound(StoreNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR_KEY, NOT_FOUND));
  }

  @ExceptionHandler(CategoryConflictException.class)
  public ResponseEntity<Map<String, String>> conflict(CategoryConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(Map.of(ERROR_KEY, exception.getMessage()));
  }

  @ExceptionHandler(StoreConflictException.class)
  public ResponseEntity<Map<String, String>> storeConflict(StoreConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(Map.of(ERROR_KEY, exception.getMessage()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException exception) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Map.of(ERROR_KEY, exception.getMessage()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException exception) {
    Throwable cause = exception.getCause();
    String message = exception.getMessage();
    if (cause instanceof MismatchedInputException
        || (message != null && message.contains("null"))) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of(ERROR_KEY, "Request body must be a JSON object"));
    }
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(ERROR_KEY, "Malformed JSON"));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<Map<String, String>> routeNotFound(NoResourceFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR_KEY, ROUTE_NOT_FOUND));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<Map<String, String>> unsupportedMethod(
      HttpRequestMethodNotSupportedException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR_KEY, ROUTE_NOT_FOUND));
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ResponseEntity<Map<String, String>> missingParameter(
      MissingServletRequestParameterException exception) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(ERROR_KEY, "Invalid request"));
  }

  @ExceptionHandler(MultipartException.class)
  public ResponseEntity<Map<String, String>> malformedMultipart(MultipartException exception) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Map.of(ERROR_KEY, "Request body must be a JSON object"));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, String>> unexpected(Exception exception) {
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(Map.of(ERROR_KEY, "Internal server error"));
  }
}
