package com.syfe.finance.transaction;

import com.syfe.finance.domain.CategoryType;
import com.syfe.finance.domain.FinancialTransaction;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class TransactionFilterTest {
    private final Root<FinancialTransaction> entry = mock(Root.class, RETURNS_DEEP_STUBS);
    private final CriteriaBuilder builder = mock(CriteriaBuilder.class);

    @Test
    void noOptionalFiltersStillRequiresOwnership() {
        var filter = new TransactionFilter(null, null, null, null, null);
        var owner = mock(Predicate.class);
        when(builder.equal(entry.get("user").get("id"), 13L)).thenReturn(owner);

        filter.ownedBy(13).toPredicate(entry, null, builder);

        verify(builder).and(new Predicate[]{owner});
        verify(entry).fetch("category", JoinType.INNER);
    }

    @Test
    void combinesEveryFilterWithOwnershipAndInclusiveBounds() {
        var first = LocalDate.of(2024, 2, 1);
        var last = LocalDate.of(2024, 2, 29);
        var filter = new TransactionFilter(first, last, 9L, " Food ", CategoryType.EXPENSE);
        filter.ownedBy(13).toPredicate(entry, null, builder);
        verify(builder).equal(entry.get("user").get("id"), 13L);
        verify(builder).greaterThanOrEqualTo(entry.get("transactionDate"), first);
        verify(builder).lessThanOrEqualTo(entry.get("transactionDate"), last);
        verify(builder).equal(entry.get("category").get("id"), 9L);
        verify(builder).literal("Food");
        verify(builder).equal(entry.get("category").get("type"), CategoryType.EXPENSE);
        var conditions = ArgumentCaptor.forClass(Predicate[].class);
        verify(builder).and(conditions.capture());
        assertThat(conditions.getValue()).hasSize(6);
    }
}
