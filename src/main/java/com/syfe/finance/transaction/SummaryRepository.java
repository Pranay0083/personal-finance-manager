package com.syfe.finance.transaction;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

/** Atomic monthly arithmetic on the connection used by the JPA transaction. */
@Repository
class SummaryRepository {
    private final JdbcClient jdbc;

    SummaryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    int add(LedgerEntry entry) {
        return jdbc.sql("""
                INSERT INTO monthly_category_summary AS s
                    (user_id, category_id, month_start, total_amount, transaction_count)
                VALUES (?, ?, ?, ?, 1)
                ON CONFLICT ON CONSTRAINT uq_summary_period DO UPDATE
                SET total_amount = s.total_amount + excluded.total_amount,
                    transaction_count = s.transaction_count + 1, updated_at = clock_timestamp()
                """).params(entry.owner(), entry.category(), entry.month(), entry.amount()).update();
    }

    int adjust(LedgerEntry entry, BigDecimal difference) {
        return jdbc.sql("""
                UPDATE monthly_category_summary SET total_amount = total_amount + ?, updated_at = clock_timestamp()
                WHERE user_id = ? AND category_id = ? AND month_start = ?
                """).params(difference, entry.owner(), entry.category(), entry.month()).update();
    }

    int remove(LedgerEntry entry) {
        int deleted = jdbc.sql("""
                DELETE FROM monthly_category_summary
                WHERE user_id = ? AND category_id = ? AND month_start = ?
                  AND transaction_count = 1 AND total_amount = ?
                """).params(entry.owner(), entry.category(), entry.month(), entry.amount()).update();
        if (deleted == 1) return deleted;
        return jdbc.sql("""
                UPDATE monthly_category_summary
                SET total_amount = total_amount - ?, transaction_count = transaction_count - 1,
                    updated_at = clock_timestamp()
                WHERE user_id = ? AND category_id = ? AND month_start = ? AND transaction_count > 1
                """).params(entry.amount(), entry.owner(), entry.category(), entry.month()).update();
    }
}
