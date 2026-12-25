package com.syfe.finance.report;

import com.syfe.finance.transaction.SummaryRepository;
import com.syfe.finance.transaction.SummaryRepository.CategoryTotal;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.syfe.finance.domain.CategoryType.EXPENSE;
import static com.syfe.finance.domain.CategoryType.INCOME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReportServiceTest {
    private final SummaryRepository summaries = mock(SummaryRepository.class);
    private final ReportService service = new ReportService(summaries);

    @Test
    void monthlyUsesOneQueryThroughTheEndOfDecember() {
        var from = LocalDate.of(2024, 12, 1);
        var until = LocalDate.of(2025, 1, 1);
        when(summaries.totalsByCategory(42, from, until)).thenReturn(List.of(
                new CategoryTotal("Salary", INCOME, new BigDecimal("100.05")),
                new CategoryTotal("Rent", EXPENSE, new BigDecimal("120.00")),
                new CategoryTotal("Food", EXPENSE, new BigDecimal("10.07"))));

        var report = service.monthly(42, 2024, 12);
        assertThat(report.month()).isEqualTo(12);
        assertThat(report.year()).isEqualTo(2024);
        assertThat(report.totalIncome()).containsOnlyKeys("Salary");
        assertThat(report.totalExpenses()).containsOnlyKeys("Rent", "Food");
        assertThat(report.netSavings()).isEqualByComparingTo("-30.02");
        verify(summaries, only()).totalsByCategory(42, from, until);
    }

    @Test
    void yearlyPreservesLargeAmountsAndOmitsMonth() {
        var from = LocalDate.of(2024, 1, 1);
        var until = from.plusYears(1);
        when(summaries.totalsByCategory(7, from, until)).thenReturn(List.of(
                new CategoryTotal("Business", INCOME, new BigDecimal("100000000000000000.01")),
                new CategoryTotal("Salary", INCOME, new BigDecimal("0.02")),
                new CategoryTotal("Rent", EXPENSE, new BigDecimal("0.01"))));
        var report = service.yearly(7, 2024);
        assertThat(report.month()).isNull();
        assertThat(report.totalIncome()).containsOnlyKeys("Salary", "Business");
        assertThat(report.netSavings()).isEqualByComparingTo("100000000000000000.02");
        verify(summaries, only()).totalsByCategory(7, from, until);
    }

    @Test
    void emptyPeriodsHaveZeroNetSavingsAndNoSyntheticCategories() {
        var report = service.monthly(1, 2024, 2);
        assertThat(report.totalExpenses()).isEmpty();
        assertThat(report.totalIncome()).isEmpty();
        assertThat(report.netSavings()).isEqualTo(new BigDecimal("0.00"));
    }
}
