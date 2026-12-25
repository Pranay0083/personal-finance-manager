package com.syfe.finance.category;

import com.syfe.finance.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for account-owned categories. */
public interface CategoryRepository extends JpaRepository<Category, Long> {
}
