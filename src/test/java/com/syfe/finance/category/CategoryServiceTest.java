package com.syfe.finance.category;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.auth.UserRepository;
import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static com.syfe.finance.domain.CategoryType.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CategoryServiceTest {
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CategoryService service = new CategoryService(categories, users);
    private final AppUser owner = new AppUser("owner@example.com", "hash", "Alex", "1234567");

    @Test
    void returnsOnlyTheRequestedCatalog() {
        var food = new Category(owner, "Food", EXPENSE, false);
        ReflectionTestUtils.setField(food, "id", 9L);
        when(categories.findByUserIdOrderById(1L)).thenReturn(List.of(food));
        assertThat(service.list(1L)).containsExactly(new CategoryResponse(9L, "Food", EXPENSE, false));
    }

    @Test
    void bindsTrimmedNameToAuthenticatedOwner() {
        when(users.getReferenceById(7L)).thenReturn(owner);
        when(categories.saveAndFlush(any())).thenAnswer(call -> {
            Category saved = call.getArgument(0);
            assertThat(saved.getUser()).isSameAs(owner);
            ReflectionTestUtils.setField(saved, "id", 10L);
            return saved;
        });
        var response = service.create(7L, new CreateCategoryRequest("  Freelance ", INCOME));
        assertThat(response).isEqualTo(new CategoryResponse(10L, "Freelance", INCOME, true));
        assertThat(response.customFlag()).isTrue();
    }

    @Test
    void missingAndProtectedCategoriesCannotBeDeleted() {
        when(categories.lockByOwnerAndName(1, "Food")).thenReturn(Optional.of(new Category(owner, "Food", EXPENSE, false)));
        assertThatThrownBy(() -> service.delete(1, "Food")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.delete(1, "Absent")).isInstanceOf(ApiException.class);
        verify(categories, never()).delete(any());
    }

    @Test
    void locksAndFlushesCustomDeletion() {
        var custom = new Category(owner, "Business", INCOME, true);
        when(categories.lockByOwnerAndName(1, "business")).thenReturn(Optional.of(custom));
        service.delete(1, " business ");
        var order = inOrder(categories);
        order.verify(categories).lockByOwnerAndName(1, "business");
        order.verify(categories).delete(custom);
        order.verify(categories).flush();
    }
}
