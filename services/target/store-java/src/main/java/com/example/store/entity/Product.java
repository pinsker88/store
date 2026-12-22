package com.example.store.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "products")
public class Product {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Nullable
  private Long id;

  @Column(name = "store_id", nullable = false)
  private Long storeId;

  @Column(name = "name", nullable = false)
  private String name;

  @Column(name = "price_cents", nullable = false)
  private Long priceCents;

  @Column(name = "stock", nullable = false)
  private Long stock;

  @Column(name = "sku")
  @Nullable
  private String sku;

  @Column(name = "category_id")
  @Nullable
  private Long categoryId;

  @Column(name = "reorder_level", nullable = false, insertable = false, updatable = false)
  private Long reorderLevel;

  protected Product() {
    storeId = 0L;
    name = "";
    priceCents = 0L;
    stock = 0L;
    reorderLevel = 0L;
  }

  public @Nullable Long getId() {
    return id;
  }

  public Long getStoreId() {
    return storeId;
  }

  public String getName() {
    return name;
  }

  public Long getPriceCents() {
    return priceCents;
  }

  public Long getStock() {
    return stock;
  }

  public @Nullable String getSku() {
    return sku;
  }

  public @Nullable Long getCategoryId() {
    return categoryId;
  }

  public Long getReorderLevel() {
    return reorderLevel;
  }
}
