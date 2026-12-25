package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Monthly totals maintained by atomic database updates. */
@Entity
@Table(name = "monthly_category_summary")
public class MonthlyCategorySummary extends PersistentEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false, updatable = false)
    private Category category;

    @Column(name = "month_start", nullable = false, updatable = false)
    private LocalDate monthStart;

    @Column(name = "total_amount", nullable = false, precision = 38, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "transaction_count", nullable = false)
    private long transactionCount;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MonthlyCategorySummary() {
    }

    /** Creates a new monthly category summary from validated values. */
    public MonthlyCategorySummary(AppUser user,
                                  Category category,
                                  LocalDate monthStart,
                                  BigDecimal totalAmount,
                                  long transactionCount,
                                  Instant updatedAt) {
        this.user = user;
        this.category = category;
        this.monthStart = monthStart;
        this.totalAmount = totalAmount;
        this.transactionCount = transactionCount;
        this.updatedAt = updatedAt;
    }

    /** @return the owning account */
    public AppUser getUser() {
        return user;
    }

    /** @return the category */
    public Category getCategory() {
        return category;
    }

    /** @return the month start */
    public LocalDate getMonthStart() {
        return monthStart;
    }

    /** @return the total amount */
    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    /** @return the transaction count */
    public long getTransactionCount() {
        return transactionCount;
    }

    /** @return the updated at */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
