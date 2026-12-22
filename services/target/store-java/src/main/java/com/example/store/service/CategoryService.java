package com.example.store.service;

import com.example.store.dto.CategoryResponse;
import com.example.store.entity.Category;
import com.example.store.repository.CategoryRepository;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class CategoryService {
  private static final Pattern CATEGORY_ID = Pattern.compile("^[0-9]{1,15}$");
  private static final String NON_EMPTY_NAME = "name must be a non-empty string";
  private static final String DUPLICATE_NAME = "Category already exists";
  private static final String IN_USE = "Category is in use and cannot be deleted";

  private final CategoryRepository categoryRepository;

  public CategoryService(CategoryRepository categoryRepository) {
    this.categoryRepository = categoryRepository;
  }

  public List<CategoryResponse> list() {
    return categoryRepository.findAllByOrderByIdAsc().stream().map(this::toResponse).toList();
  }

  public CategoryResponse create(@Nullable Object nameValue) {
    if (!(nameValue instanceof String name)
        || isBlankAfterJavaScriptTrim(name)
        || name.indexOf('\0') >= 0) {
      throw new IllegalArgumentException(NON_EMPTY_NAME);
    }
    try {
      Category saved = categoryRepository.saveAndFlush(new Category(name));
      return toResponse(saved);
    } catch (DataIntegrityViolationException exception) {
      throw new CategoryConflictException(DUPLICATE_NAME);
    }
  }

  public void delete(String idText) {
    if (!CATEGORY_ID.matcher(idText).matches()) {
      throw new CategoryNotFoundException();
    }
    final long id;
    try {
      id = Long.parseLong(idText);
    } catch (NumberFormatException exception) {
      throw new CategoryNotFoundException();
    }

    Optional<Category> category = categoryRepository.findById(id);
    if (category.isEmpty()) {
      throw new CategoryNotFoundException();
    }
    try {
      categoryRepository.deleteById(id);
    } catch (DataIntegrityViolationException exception) {
      throw new CategoryConflictException(IN_USE);
    }
  }

  private CategoryResponse toResponse(Category category) {
    Long id = category.getId();
    if (id == null) {
      throw new IllegalStateException("Generated category id is missing");
    }
    return new CategoryResponse(id, category.getName());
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
