package com.syfe.finance.goal;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Only remaining amount is floored. Progress can be negative or exceed the target. */
@Component
class GoalProgressCalculator {
    GoalResponse calculate(GoalProgressRepository.Row row) {
        BigDecimal net = row.net().setScale(2);
        BigDecimal percent = net.movePointRight(2).divide(row.targetAmount(), 2, RoundingMode.HALF_UP);
        BigDecimal remaining = row.targetAmount().subtract(net).max(BigDecimal.ZERO).setScale(2);
        return new GoalResponse(row.id(), row.goalName(), row.targetAmount(), row.targetDate(),
                row.startDate(), net, percent, remaining);
    }
}
