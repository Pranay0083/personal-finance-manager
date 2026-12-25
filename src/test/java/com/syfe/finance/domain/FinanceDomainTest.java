package com.syfe.finance.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FinanceDomainTest {
    private final AppUser owner = new AppUser("alex@example.com", "encoded", "Alex Patel", "+0123456789");
    private final LocalDate start = LocalDate.of(2024, 2, 1);
    private final Instant recorded = Instant.parse("2024-02-29T22:45:00Z");

    @Test
    void accountPreservesPhoneFormattingBeforePersistence() {
        assertThat(owner.getId()).isNull();
        assertThat(owner.getUsername()).isEqualTo("alex@example.com");
        assertThat(owner.getFullName()).isEqualTo("Alex Patel");
        assertThat(owner.getPhoneNumber()).isEqualTo("+0123456789");
        assertThat(owner.getPasswordHash()).isEqualTo("encoded");
    }

    @Test
    void reassignmentChangesClassificationButKeepsTheOwnerAndOriginalDate() {
        var food = new Category(owner, "Food", CategoryType.EXPENSE, false);
        var refund = new Category(owner, "Refund", CategoryType.INCOME, true);
        var entry = new FinancialTransaction(owner, food, BigDecimal.TEN, start, "Pending");
        assertThat(entry.getCategory().isCustom()).isFalse();

        entry.revise(refund, new BigDecimal("9.98"), null);

        assertThat(entry.getTransactionDate()).isEqualTo(start);
        assertThat(entry.getUser()).isSameAs(owner);
        assertThat(entry.getCategory().getUser()).isSameAs(owner);
        assertThat(entry.getCategory().getType()).isEqualTo(CategoryType.INCOME);
        assertThat(entry.getCategory().getName()).isEqualTo("Refund");
        assertThat(entry.getDescription()).isNull();
        assertThat(entry.getAmount()).isEqualByComparingTo("9.98");
    }

    @Test
    void monthlyTotalsCanExceedSingleEntryPrecision() {
        var salary = new Category(owner, "Salary", CategoryType.INCOME, false);
        var total = new BigDecimal("100000000000000000.01");
        var summary = new MonthlyCategorySummary(owner, salary, start, total, 2, recorded);
        assertThat(summary.getMonthStart()).isEqualTo(start);
        assertThat(summary.getUser()).isSameAs(owner);
        assertThat(summary.getCategory()).isSameAs(salary);
        assertThat(summary.getTotalAmount()).isEqualTo(total);
        assertThat(summary.getTransactionCount()).isEqualTo(2);
        assertThat(summary.getUpdatedAt()).isEqualTo(recorded);
    }

    @Test
    void laterGoalChangesPreserveHistoricalTargets() {
        var goal = new SavingsGoal(owner, "Trip", BigDecimal.TEN, start, start.plusYears(1));
        var event = new SavingsGoalHistory(goal, GoalEventType.UPDATED, goal.getTargetAmount(),
                BigDecimal.valueOf(20), goal.getTargetDate(), start.plusYears(2), recorded);
        goal.reviseTarget(event.getNewTargetAmount(), event.getNewTargetDate());
        goal.reviseTarget(BigDecimal.valueOf(30), start.plusYears(3));

        assertThat(goal.getStartDate()).isEqualTo(start);
        assertThat(goal.getUser()).isSameAs(owner);
        assertThat(goal.getGoalName()).isEqualTo("Trip");
        assertThat(goal.getTargetAmount()).isEqualByComparingTo("30");
        assertThat(goal.getTargetDate()).isEqualTo(start.plusYears(3));
        assertThat(event.getGoal()).isSameAs(goal);
        assertThat(event.getEventType()).isEqualTo(GoalEventType.UPDATED);
        assertThat(event.getOldTargetAmount()).isEqualTo(BigDecimal.TEN);
        assertThat(event.getNewTargetAmount()).isEqualByComparingTo("20");
        assertThat(event.getOldTargetDate()).isEqualTo(start.plusYears(1));
        assertThat(event.getNewTargetDate()).isEqualTo(start.plusYears(2));
        assertThat(event.getCreatedAt()).isEqualTo(recorded);
    }
}
