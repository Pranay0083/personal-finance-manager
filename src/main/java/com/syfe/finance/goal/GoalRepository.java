package com.syfe.finance.goal;

import com.syfe.finance.domain.SavingsGoal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

/** Serialize updates before reading the previous target for history. */
interface GoalRepository extends JpaRepository<SavingsGoal, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SavingsGoal> findByIdAndUserId(long id, long userId);
}
