package com.syfe.finance.domain;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Run with ./mvnw -Dtest=FinanceSchemaIT test against a disposable PostgreSQL database. */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FinanceSchemaIT {
    private static final LocalDate START = LocalDate.of(2024, 1, 1);
    private static final BigDecimal AMOUNT = new BigDecimal("25.50");

    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    private AppUser owner;
    private Category category;

    @BeforeEach
    void seed() {
        owner = account("a@example.com");
        category = new Category(owner, "Food", CategoryType.EXPENSE, false);
        em.persist(category);
        em.flush();
    }

    private AppUser account(String email) {
        var user = new AppUser(email, "encoded", "Test User", "+1234567890");
        em.persist(user);
        return user;
    }

    @Test
    void mapsAllEntitiesAndCascadesOnlyGoalHistory() {
        var entry = new FinancialTransaction(owner, category, AMOUNT, START, null);
        var summary = new MonthlyCategorySummary(owner, category, START, AMOUNT, 1, Instant.now());
        var goal = new SavingsGoal(owner, "Trip", AMOUNT, START, START.plusYears(1));
        em.persist(entry);
        em.persist(summary);
        em.persist(goal);
        var history = new SavingsGoalHistory(goal, GoalEventType.CREATED, null, AMOUNT,
                null, goal.getTargetDate(), Instant.now());
        em.persist(history);
        em.flush();
        em.clear();

        var loaded = em.find(FinancialTransaction.class, entry.getId());
        assertThat(loaded.getUser().getUsername()).isEqualTo("a@example.com");
        assertThat(loaded.getCategory().getType()).isEqualTo(CategoryType.EXPENSE);
        assertThat(em.find(MonthlyCategorySummary.class, summary.getId()).getTotalAmount()).isEqualTo(AMOUNT);
        assertThat(em.find(SavingsGoalHistory.class, history.getId()).getEventType()).isEqualTo(GoalEventType.CREATED);
        em.remove(em.find(SavingsGoal.class, goal.getId()));
        em.flush();
        em.clear();
        assertThat(em.find(SavingsGoalHistory.class, history.getId())).isNull();
        assertThat(em.find(FinancialTransaction.class, entry.getId())).isNotNull();
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
        reject("uq_user_email", "insert into app_user(username,password_hash,full_name,phone_number) values (?,?,?,?)",
                "A@example.com", "encoded", "Another User", "+1234567890");
    }

    @Test
    void categoryNamesAreUniqueOnlyWithinOneAccount() {
        em.persist(new Category(account("b@example.com"), "Food", CategoryType.EXPENSE, false));
        em.flush();
        reject("uq_category_owner_name", "insert into category(user_id,name,type,is_custom) values (?,?,?,?)",
                owner.getId(), "FOOD", "INCOME", true);
    }

    @Test
    void rejectsAnotherOwnersCategoryInLedger() {
        reject("fk_transaction_owned_category",
                "insert into financial_transaction(user_id,category_id,amount,transaction_date) values (?,?,?,?)",
                account("b@example.com").getId(), category.getId(), AMOUNT, START);
    }

    @Test
    void rejectsAnotherOwnersCategoryInSummary() {
        reject("fk_summary_owned_category", summaryInsert(), account("b@example.com").getId(), category.getId(), START, AMOUNT, 1);
    }

    @Test
    void rejectsDuplicateMonthlyTotals() {
        jdbc.update(summaryInsert(), owner.getId(), category.getId(), START, AMOUNT, 1);
        reject("uq_summary_period", summaryInsert(), owner.getId(), category.getId(), START, AMOUNT, 1);
    }

    @Test
    void rejectsMidMonthSummaryKey() {
        reject("ck_summary_month", summaryInsert(), owner.getId(), category.getId(), START.plusDays(1), AMOUNT, 1);
    }

    @Test
    void rejectsEmptySummary() {
        reject("ck_summary_count", summaryInsert(), owner.getId(), category.getId(), START, AMOUNT, 0);
    }

    @Test
    void rejectsUnchangedTargetHistory() {
        var goal = new SavingsGoal(owner, "Trip", AMOUNT, START, START.plusYears(1));
        em.persist(goal);
        reject("ck_history_transition", """
                insert into savings_goal_history(goal_id,event_type,old_target_amount,new_target_amount,
                    old_target_date,new_target_date) values (?, 'UPDATED', ?, ?, ?, ?)
                """, goal.getId(), AMOUNT, AMOUNT, goal.getTargetDate(), goal.getTargetDate());
    }

    private String summaryInsert() {
        return """
                insert into monthly_category_summary(user_id,category_id,month_start,total_amount,transaction_count)
                values (?,?,?,?,?)
                """;
    }

    private void reject(String constraint, String sql, Object... values) {
        assertThatThrownBy(() -> jdbc.update(sql, values))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining(constraint);
    }
}
