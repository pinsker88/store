package com.example.store.service;

public class StoreNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public StoreNotFoundException() {
    super("Not found");
  }
}
