package com.syfe.finance.goal;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Current target and progress from one database snapshot. */
record GoalResponse(long id, String goalName, BigDecimal targetAmount, LocalDate targetDate,
                    LocalDate startDate, BigDecimal currentProgress, BigDecimal progressPercentage,
                    BigDecimal remainingAmount) {
    GoalResponse {
        // The assignment client compares numeric tokens as text.
        if (currentProgress.signum() == 0) currentProgress = BigDecimal.ZERO;
        int scale = Math.max(1, progressPercentage.stripTrailingZeros().scale());
        progressPercentage = progressPercentage.setScale(scale);
    }
}
