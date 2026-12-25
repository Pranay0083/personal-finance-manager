package com.syfe.finance.goal;

import com.syfe.finance.domain.SavingsGoalHistory;
import org.springframework.data.repository.Repository;

/** Append-only while the parent goal exists. */
interface GoalHistoryRepository extends Repository<SavingsGoalHistory, Long> {
    SavingsGoalHistory save(SavingsGoalHistory event);
}
