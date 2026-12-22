package com.example.store.service;

import com.example.store.dto.ProductResponse;
import com.example.store.dto.StoreRequest;
import com.example.store.dto.StoreResponse;
import com.example.store.entity.Product;
import com.example.store.entity.Store;
import com.example.store.repository.ProductRepository;
import com.example.store.repository.StoreRepository;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoreService {
  private static final Pattern STORE_ID = Pattern.compile("^[0-9]{1,15}$");
  private static final String NAME_ERROR = "name must be a non-empty string";
  private static final String LOCATION_ERROR = "location must be a non-empty string";
  private static final String DELETE_CONFLICT = "Store has products and cannot be deleted";
  private static final String MISSING_STORE_ID = "Generated store id is missing";
  private static final String MISSING_PRODUCT_ID = "Generated product id is missing";

  private final StoreRepository storeRepository;
  private final ProductRepository productRepository;

  public StoreService(StoreRepository storeRepository, ProductRepository productRepository) {
    this.storeRepository = storeRepository;
    this.productRepository = productRepository;
  }

  public List<StoreResponse> list() {
    return storeRepository.findAllByOrderByIdAsc().stream().map(this::toResponse).toList();
  }

  public StoreResponse create(StoreRequest request) {
    String name = requireString(request.name(), NAME_ERROR);
    String location = requireString(request.location(), LOCATION_ERROR);
    return toResponse(storeRepository.saveAndFlush(new Store(name, location)));
  }

  public StoreResponse get(String rawId) {
    return toResponse(findById(rawId));
  }

  public void ensureExists(String rawId) {
    findById(rawId);
  }

  @Transactional
  public StoreResponse update(String rawId, StoreRequest request) {
    Store store = findById(rawId);
    String name = requireString(request.name(), NAME_ERROR);
    String location = requireString(request.location(), LOCATION_ERROR);
    store.setName(name);
    store.setLocation(location);
    storeRepository.flush();
    return toResponse(store);
  }

  public void delete(String rawId) {
    Store store = findById(rawId);
    Long id = store.getId();
    if (id == null) {
      throw new IllegalStateException(MISSING_STORE_ID);
    }
    try {
      storeRepository.deleteById(id);
    } catch (DataIntegrityViolationException exception) {
      throw new StoreConflictException(DELETE_CONFLICT);
    }
  }

  public List<ProductResponse> getProducts(String rawId) {
    Store store = findById(rawId);
    Long storeId = store.getId();
    if (storeId == null) {
      throw new IllegalStateException(MISSING_STORE_ID);
    }
    return productRepository.findAllByStoreIdOrderByIdAsc(storeId).stream()
        .map(this::toProductResponse)
        .toList();
  }

  private Store findById(String rawId) {
    if (!STORE_ID.matcher(rawId).matches()) {
      throw new StoreNotFoundException();
    }
    long id = Long.parseLong(rawId);
    Optional<Store> store = storeRepository.findById(id);
    if (store.isEmpty()) {
      throw new StoreNotFoundException();
    }
    return store.orElseThrow();
  }

  private StoreResponse toResponse(Store store) {
    Long id = store.getId();
    if (id == null) {
      throw new IllegalStateException(MISSING_STORE_ID);
    }
    return new StoreResponse(id, store.getName(), store.getLocation());
  }

  private ProductResponse toProductResponse(Product product) {
    Long id = product.getId();
    if (id == null) {
      throw new IllegalStateException(MISSING_PRODUCT_ID);
    }
    return new ProductResponse(
        id,
        product.getStoreId(),
        product.getName(),
        product.getPriceCents(),
        product.getStock(),
        product.getSku(),
        product.getCategoryId(),
        product.getReorderLevel());
  }

  private static String requireString(@Nullable String value, String error) {
    if (value == null || isBlankAfterJavaScriptTrim(value) || value.indexOf('\0') >= 0) {
      throw new IllegalArgumentException(error);
    }
    return value;
  }

  private static boolean isBlankAfterJavaScriptTrim(String value) {
    int start = 0;
    int end = value.length();
    while (start < end) {
      int codePoint = value.codePointAt(start);
      if (!isJavaScriptWhitespace(codePoint)) {
        break;
      }
      start += Character.charCount(codePoint);
    }
    while (start < end) {
      int codePoint = value.codePointBefore(end);
      if (!isJavaScriptWhitespace(codePoint)) {
        break;
      }
      end -= Character.charCount(codePoint);
    }
    return start == end;
  }

  private static boolean isJavaScriptWhitespace(int codePoint) {
    return (codePoint >= '\t' && codePoint <= '\r')
        || Character.isSpaceChar(codePoint)
        || codePoint == '\ufeff';
  }
}
