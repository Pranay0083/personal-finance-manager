package com.syfe.finance.goal;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.syfe.finance.api.MoneyAmount;
import jakarta.validation.constraints.AssertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Only supplied, non-null target fields can change. */
final class UpdateGoalRequest {
    @JsonSetter(nulls = Nulls.FAIL)
    @MoneyAmount
    BigDecimal targetAmount;

    @JsonSetter(nulls = Nulls.FAIL)
    LocalDate targetDate;

    @AssertTrue(message = "Supply targetAmount or targetDate")
    boolean isTargetPresent() {
        return targetAmount != null || targetDate != null;
    }
}
