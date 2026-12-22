package com.example.store.service;

public class CategoryConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public CategoryConflictException(String message) {
    super(message);
  }
}
