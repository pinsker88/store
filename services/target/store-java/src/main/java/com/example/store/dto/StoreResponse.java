package com.example.store.dto;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

@JsonPropertyOrder({"id", "name", "location"})
public record StoreResponse(long id, String name, String location) {}
