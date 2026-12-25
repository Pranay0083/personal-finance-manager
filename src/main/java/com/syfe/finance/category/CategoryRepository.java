package com.syfe.finance.category;

import com.syfe.finance.domain.Category;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Persistence for account-owned categories. */
public interface CategoryRepository extends JpaRepository<Category, Long> {
    /** Lists one account's defaults and custom categories in creation order. */
    List<Category> findByUserIdOrderById(long userId);

    /** Locks the owner's matching category until deletion commits or rolls back. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.user.id = :userId and lower(c.name) = lower(:name)")
    Optional<Category> lockByOwnerAndName(long userId, String name);
}
