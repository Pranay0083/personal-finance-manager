package com.syfe.finance.goal;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Fetches goals and net savings together, sharing calculations for identical start dates. */
@Repository
class GoalProgressRepository {
    record Row(long id, String goalName, BigDecimal targetAmount, LocalDate targetDate,
               LocalDate startDate, BigDecimal net) {}

    // The first summary month is also the exclusive upper bound of the ledger range.
    // Separate aggregates avoid multiplying entries by the number of category summaries.
    private static final String SQL = """
            WITH selected AS (
                SELECT id, goal_name, target_amount, target_date, start_date
                FROM savings_goal WHERE user_id = :owner AND (:allGoals OR id = :goalId)
            ), bounds AS (
                SELECT DISTINCT start_date,
                    CASE WHEN extract(day FROM start_date) = 1 THEN start_date
                         ELSE (date_trunc('month', start_date::timestamp) + interval '1 month')::date
                    END AS first_month
                FROM selected WHERE start_date <= :today
            ), partial AS (
                SELECT b.start_date, sum(CASE WHEN c.type = 'INCOME' THEN t.amount ELSE -t.amount END) AS net
                FROM bounds b
                JOIN financial_transaction t ON t.user_id = :owner AND t.transaction_date >= b.start_date
                    AND t.transaction_date < b.first_month AND t.transaction_date <= :today
                JOIN category c ON c.id = t.category_id
                WHERE b.start_date < b.first_month
                GROUP BY b.start_date
            ), monthly AS (
                SELECT b.start_date, sum(CASE WHEN c.type = 'INCOME' THEN s.total_amount ELSE -s.total_amount END) AS net
                FROM bounds b
                JOIN monthly_category_summary s ON s.user_id = :owner
                    AND s.month_start >= b.first_month AND s.month_start <= :today
                JOIN category c ON c.id = s.category_id
                GROUP BY b.start_date
            )
            SELECT g.*, coalesce(p.net, 0) + coalesce(m.net, 0) AS net
            FROM selected g
            LEFT JOIN partial p ON p.start_date = g.start_date
            LEFT JOIN monthly m ON m.start_date = g.start_date
            ORDER BY g.id
            """;

    private final JdbcClient jdbc;

    GoalProgressRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Row> read(long owner, Long goalId, LocalDate today) {
        return jdbc.sql(SQL).param("owner", owner).param("today", today)
                .param("allGoals", goalId == null).param("goalId", goalId == null ? 0L : goalId)
                .query(Row.class).list();
    }
}
