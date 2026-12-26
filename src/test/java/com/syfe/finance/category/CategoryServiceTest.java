package com.syfe.finance.category;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.auth.UserRepository;
import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.SQLException;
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
        ReflectionTestUtils.setField(custom, "id", 10L);
        when(categories.lockByOwnerAndName(1, "business")).thenReturn(Optional.of(custom));
        service.delete(1, " business ");
        var order = inOrder(categories);
        order.verify(categories).lockByOwnerAndName(1, "business");
        order.verify(categories).isReferenced(1, 10);
        order.verify(categories).delete(custom);
        order.verify(categories).flush();
    }

    @Test
    void duplicateNameNeverReachesInsert() {
        when(categories.findOwnedId(1, "food")).thenReturn(Optional.of(9L));
        assertThatThrownBy(() -> service.create(1, new CreateCategoryRequest("food", INCOME)))
                .isInstanceOf(ApiException.class).hasMessage("Category already exists");
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void detectsReferencesBeforeDeleting() {
        stubCustom();
        when(categories.isReferenced(1, 10)).thenReturn(true);
        assertThatThrownBy(() -> service.delete(1, "Business"))
                .isInstanceOf(ApiException.class).hasMessage("Category is in use");
        verify(categories, never()).delete(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"23001", "23503"})
    void handlesUnnamedPostgresRestrictionsDuringFlush(String state) {
        stubCustom();
        doThrow(new DataIntegrityViolationException("delete", new SQLException("restricted", state)))
                .when(categories).flush();
        assertThatThrownBy(() -> service.delete(1, "Business"))
                .isInstanceOf(ApiException.class).hasMessage("Category is in use");
    }

    @Test
    void unrelatedIntegrityFailuresAreNotHidden() {
        stubCustom();
        var failure = new DataIntegrityViolationException("delete", new SQLException("unexpected", "23514"));
        doThrow(failure).when(categories).flush();
        assertThatThrownBy(() -> service.delete(1, "Business")).isSameAs(failure);
    }

    private void stubCustom() {
        var custom = new Category(owner, "Business", INCOME, true);
        ReflectionTestUtils.setField(custom, "id", 10L);
        when(categories.lockByOwnerAndName(1, "Business")).thenReturn(Optional.of(custom));
    }
}
