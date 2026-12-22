package com.example.store.dto;

import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;

public record StoreRequest(
    @NotBlank(message = "name must be a non-empty string") @Nullable String name,
    @NotBlank(message = "location must be a non-empty string") @Nullable String location) {}
