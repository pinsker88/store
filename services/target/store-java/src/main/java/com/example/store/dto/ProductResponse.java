package com.example.store.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.ALWAYS)
@JsonPropertyOrder({
  "id",
  "storeId",
  "name",
  "priceCents",
  "stock",
  "sku",
  "categoryId",
  "reorderLevel"
})
public record ProductResponse(
    long id,
    long storeId,
    String name,
    long priceCents,
    long stock,
    @Nullable String sku,
    @Nullable Long categoryId,
    long reorderLevel) {}
