package com.syfe.finance.category;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.auth.UserRepository;
import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static com.syfe.finance.domain.CategoryType.EXPENSE;
import static com.syfe.finance.domain.CategoryType.INCOME;

/** Manages each account's category catalog. */
@Service
public class CategoryService {
    private static final List<String> EXPENSES = List.of(
            "Food", "Rent", "Transportation", "Entertainment", "Healthcare", "Utilities");

    private final CategoryRepository categories;
    private final UserRepository users;

    CategoryService(CategoryRepository categories, UserRepository users) {
        this.users = users;
        this.categories = categories;
    }

    /** Inserts protected defaults within the registration transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void seedDefaults(AppUser user) {
        var defaults = new ArrayList<Category>();
        defaults.add(new Category(user, "Salary", INCOME, false));
        EXPENSES.forEach(name -> defaults.add(new Category(user, name, EXPENSE, false)));
        categories.saveAll(defaults);
    }

    @Transactional(readOnly = true)
    List<CategoryResponse> list(long ownerId) {
        return categories.findByUserIdOrderById(ownerId).stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    CategoryResponse create(long ownerId, CreateCategoryRequest request) {
        if (categories.findOwnedId(ownerId, request.name()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Category already exists");
        }
        var category = new Category(users.getReferenceById(ownerId), request.name(), request.type(), true);
        // The unique index also handles competing requests for the same name.
        return CategoryResponse.from(categories.saveAndFlush(category));
    }

    @Transactional
    void delete(long ownerId, String name) {
        var category = categories.lockByOwnerAndName(ownerId, name.strip())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
        if (!category.isCustom()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Default categories cannot be deleted");
        }
        if (categories.isReferenced(ownerId, category.getId())) {
            throw categoryInUse();
        }
        try {
            categories.delete(category);
            categories.flush();
        } catch (DataIntegrityViolationException ex) {
            // A concurrent reference can still be rejected by PostgreSQL. Hibernate may omit
            // the constraint name for RESTRICT, so inspect SQLSTATE only on this delete.
            if (ex.getMostSpecificCause() instanceof SQLException sql
                    && ("23001".equals(sql.getSQLState()) || "23503".equals(sql.getSQLState()))) {
                throw categoryInUse();
            }
            throw ex;
        }
    }

    private static ApiException categoryInUse() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Category is in use");
    }
}
