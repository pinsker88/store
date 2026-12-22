package com.example.store.repository;

import com.example.store.entity.Store;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreRepository extends JpaRepository<Store, Long> {
  List<Store> findAllByOrderByIdAsc();
}
