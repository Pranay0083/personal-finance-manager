package com.syfe.finance.transaction;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.category.CategoryRepository;
import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import com.syfe.finance.domain.CategoryType;
import com.syfe.finance.domain.FinancialTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionServiceTest {
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final TransactionRepository ledger = mock(TransactionRepository.class);
    private final SummaryRepository totals = mock(SummaryRepository.class);
    private final TransactionService service = new TransactionService(ledger, categories, new SummaryUpdater(totals));
    private final AppUser owner = new AppUser("alex@example.com", "encoded", "Alex", "1234567");
    private final Category food = new Category(owner, "Food", CategoryType.EXPENSE, false);
    private final Category salary = new Category(owner, "Salary", CategoryType.INCOME, false);
    private final LocalDate date = LocalDate.of(2024, 2, 29);
    private final FinancialTransaction entry = new FinancialTransaction(owner, food, BigDecimal.TEN, date, "Lunch");
    private final LedgerEntry original = new LedgerEntry(1, 2, date.withDayOfMonth(1), BigDecimal.TEN);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(owner, "id", 1L);
        ReflectionTestUtils.setField(food, "id", 2L);
        ReflectionTestUtils.setField(salary, "id", 3L);
        ReflectionTestUtils.setField(entry, "id", 4L);
        when(ledger.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(entry));
    }

    @Test
    void creationUsesTheLedgerMonthAndCanonicalCategory() {
        when(categories.lockByOwnerAndName(1, "food")).thenReturn(Optional.of(food));
        when(ledger.saveAndFlush(any())).thenAnswer(call -> {
            FinancialTransaction saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 4L);
            return saved;
        });
        when(totals.add(original)).thenReturn(1);
        var result = service.create(1, new CreateTransactionRequest(BigDecimal.TEN, date, " food ", "Lunch"));
        assertThat(result).isEqualTo(new TransactionResponse(4, new BigDecimal("10.00"), date,
                "Food", "Lunch", CategoryType.EXPENSE));
        verify(totals).add(original);
    }

    @Test
    void correctionUsesSignedDifferenceWithoutTouchingCount() {
        when(categories.lockOwnedInOrder(1, List.of(2L))).thenReturn(List.of(food));
        var patch = new UpdateTransactionRequest();
        patch.amount = new BigDecimal("8.15");
        when(totals.adjust(original, new BigDecimal("-1.85"))).thenReturn(1);
        var result = service.update(1, 4, patch);
        assertThat(result.description()).isEqualTo("Lunch");
        verify(totals).adjust(original, new BigDecimal("-1.85"));
        verifyNoMoreInteractions(totals);
    }

    @Test
    void categoryMoveRemovesTheOriginalAmountBeforeAddingTheReplacement() {
        when(categories.findOwnedId(1, "Salary")).thenReturn(Optional.of(3L));
        when(categories.lockOwnedInOrder(1, List.of(2L, 3L))).thenReturn(List.of(food, salary));
        var patch = new UpdateTransactionRequest();
        patch.category = "Salary";
        patch.amount = BigDecimal.ONE;
        var replacement = new LedgerEntry(1, 3, original.month(), BigDecimal.ONE);
        when(totals.remove(original)).thenReturn(1);
        when(totals.add(replacement)).thenReturn(1);
        assertThat(service.update(1, 4, patch).type()).isEqualTo(CategoryType.INCOME);
        var order = inOrder(totals);
        order.verify(totals).remove(original);
        order.verify(totals).add(replacement);
    }

    @Test
    void descriptionOnlyEditNeverWritesSummary() {
        var patch = new UpdateTransactionRequest();
        patch.setDescription(null);
        assertThat(service.update(1, 4, patch).description()).isNull();
        verifyNoInteractions(totals, categories);
    }

    @Test
    void refusesAnUnavailableDestinationBeforeWritingAnything() {
        when(categories.findOwnedId(1, "Salary")).thenReturn(Optional.of(3L));
        when(categories.lockOwnedInOrder(1, List.of(2L, 3L))).thenReturn(List.of(food));
        var patch = new UpdateTransactionRequest();
        patch.category = "Salary";
        assertThatThrownBy(() -> service.update(1, 4, patch)).isInstanceOf(ApiException.class);
        verify(ledger, never()).flush();
        verifyNoInteractions(totals);
    }

    @Test
    void deletionAbortsWhenOriginalContributionIsMissing() {
        when(categories.lockOwnedInOrder(1, List.of(2L))).thenReturn(List.of(food));
        assertThatThrownBy(() -> service.delete(1, 4)).isInstanceOf(IllegalStateException.class);
        var order = inOrder(ledger, totals);
        order.verify(ledger).delete(entry);
        order.verify(ledger).flush();
        order.verify(totals).remove(original);
    }

    @Test
    void distinguishMissingFromForbiddenWithoutLoadingAnotherUsersEntry() {
        when(ledger.existsById(4L)).thenReturn(true);
        assertThatThrownBy(() -> service.delete(2, 4)).hasMessage("Access denied");
        assertThatThrownBy(() -> service.delete(2, 5)).hasMessage("Transaction not found");
        verifyNoInteractions(categories, totals);
    }

    @Test
    void reversedRangeDoesNotQueryTheDatabase() {
        var filter = new TransactionFilter(date, date.minusDays(1), null, null, null);
        assertThatThrownBy(() -> service.list(1, filter)).isInstanceOf(ApiException.class);
        verifyNoInteractions(ledger);
    }
}
