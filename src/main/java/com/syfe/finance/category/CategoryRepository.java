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

    /** Check both restricted foreign keys while the caller holds the category lock. */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM financial_transaction
                           WHERE user_id = :userId AND category_id = :categoryId)
                OR EXISTS (SELECT 1 FROM monthly_category_summary
                           WHERE user_id = :userId AND category_id = :categoryId)
            """, nativeQuery = true)
    boolean isReferenced(long userId, long categoryId);

    /** Resolves the requested category before acquiring multiple locks in ID order. */
    @Query("select c.id from Category c where c.user.id = :userId and lower(c.name) = lower(:name)")
    Optional<Long> findOwnedId(long userId, String name);

    /** Serializes changes to both categories in a consistent order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.user.id = :userId and c.id in :ids order by c.id")
    List<Category> lockOwnedInOrder(long userId, List<Long> ids);
}
