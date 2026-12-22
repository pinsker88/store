package com.example.store;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.store.repository.CategoryRepository;
import com.example.store.service.CategoryService;
import java.util.List;
import org.junit.jupiter.api.Test;

class CategoryServiceValidationTest {
  @Test
  void rejectsNamesContainingOnlyJavaScriptTrimWhitespaceWithoutDatabaseAccess() {
    CategoryRepository repository = mock(CategoryRepository.class);
    CategoryService service = new CategoryService(repository);

    for (String whitespace : List.of("\t", "\u00a0", "\ufeff", "\u2003")) {
      assertThatIllegalArgumentException().isThrownBy(() -> service.create(whitespace));
    }

    verifyNoInteractions(repository);
  }
}
