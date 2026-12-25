package com.syfe.finance.transaction;

import com.syfe.finance.domain.FinancialTransaction;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Immutable contribution captured before the managed entity changes. */
record LedgerEntry(long owner, long category, LocalDate month, BigDecimal amount) {
    static LedgerEntry snapshot(FinancialTransaction entry) {
        return new LedgerEntry(entry.getUser().getId(), entry.getCategory().getId(),
                entry.getTransactionDate().withDayOfMonth(1), entry.getAmount());
    }
}
