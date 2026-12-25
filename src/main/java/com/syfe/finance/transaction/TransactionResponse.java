package com.syfe.finance.transaction;

import com.syfe.finance.domain.CategoryType;
import com.syfe.finance.domain.FinancialTransaction;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ledger item without persistence or account details. */
record TransactionResponse(long id, BigDecimal amount, LocalDate date, String category,
                           String description, CategoryType type) {
    static TransactionResponse from(FinancialTransaction entry) {
        var category = entry.getCategory();
        return new TransactionResponse(entry.getId(), entry.getAmount().setScale(2), entry.getTransactionDate(),
                category.getName(), entry.getDescription(), category.getType());
    }
}
