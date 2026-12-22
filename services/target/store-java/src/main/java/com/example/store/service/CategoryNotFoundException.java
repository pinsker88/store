package com.example.store.service;

public class CategoryNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public CategoryNotFoundException() {
    super("Not found");
  }
}
