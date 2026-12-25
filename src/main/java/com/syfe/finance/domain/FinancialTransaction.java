package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A ledger entry with a fixed account and transaction date. */
@Entity
@Table(name = "financial_transaction")
public class FinancialTransaction extends PersistentEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "transaction_date", nullable = false, updatable = false)
    private LocalDate transactionDate;

    @Column(name = "description")
    private String description;

    protected FinancialTransaction() {
    }

    /** Creates a new financial transaction from validated values. */
    public FinancialTransaction(AppUser user,
                                Category category,
                                BigDecimal amount,
                                LocalDate transactionDate,
                                String description) {
        this.user = user;
        this.category = category;
        this.amount = amount;
        this.transactionDate = transactionDate;
        this.description = description;
    }

    /** @return the owning account */
    public AppUser getUser() {
        return user;
    }

    /** @return the category */
    public Category getCategory() {
        return category;
    }

    /** @return the amount */
    public BigDecimal getAmount() {
        return amount;
    }

    /** @return the transaction date */
    public LocalDate getTransactionDate() {
        return transactionDate;
    }

    /** @return the description */
    public String getDescription() {
        return description;
    }

    /** Applies resolved values while preserving the original owner and date. */
    public void revise(Category category, BigDecimal amount, String description) {
        this.category = category;
        this.amount = amount;
        this.description = description;
    }
}
