package com.example.store.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

public record CreateCategoryRequest(@JsonProperty("name") @Nullable Object name) {}
