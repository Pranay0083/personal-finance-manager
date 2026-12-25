package com.syfe.finance.transaction;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.domain.CategoryType;
import com.syfe.finance.domain.FinancialTransaction;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;

/** Optional inclusive filters, always scoped to the authenticated owner. */
record TransactionFilter(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                         @Positive Long categoryId,
                         @Pattern(regexp = "(?s)(?=.*\\S)[^\\x00]*") String category,
                         CategoryType type) {
    Specification<FinancialTransaction> ownedBy(long owner) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw ApiException.invalid("endDate", "Must be on or after startDate");
        }
        return (root, query, cb) -> {
            root.fetch("category", JoinType.INNER);
            var clauses = new ArrayList<Predicate>();
            clauses.add(cb.equal(root.get("user").get("id"), owner));
            if (startDate != null) clauses.add(cb.greaterThanOrEqualTo(root.get("transactionDate"), startDate));
            if (endDate != null) clauses.add(cb.lessThanOrEqualTo(root.get("transactionDate"), endDate));
            var group = root.get("category");
            if (categoryId != null) clauses.add(cb.equal(group.get("id"), categoryId));
            if (category != null) clauses.add(cb.equal(cb.lower(group.get("name")), cb.lower(cb.literal(category.strip()))));
            if (type != null) clauses.add(cb.equal(group.get("type"), type));
            return cb.and(clauses.toArray(Predicate[]::new));
        };
    }
}
