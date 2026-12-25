package com.syfe.finance.category;

import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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

    CategoryService(CategoryRepository categories) {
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
}
