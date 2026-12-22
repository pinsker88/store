package com.example.store.repository;

import com.example.store.entity.Product;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
  List<Product> findAllByStoreIdOrderByIdAsc(long storeId);
}
