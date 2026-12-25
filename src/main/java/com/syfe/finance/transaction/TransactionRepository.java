package com.syfe.finance.transaction;

import com.syfe.finance.domain.FinancialTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

/** Ledger persistence with a per-entry lock for concurrent edits. */
interface TransactionRepository extends JpaRepository<FinancialTransaction, Long>,
        JpaSpecificationExecutor<FinancialTransaction> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FinancialTransaction> findByIdAndUserId(long id, long userId);
}
