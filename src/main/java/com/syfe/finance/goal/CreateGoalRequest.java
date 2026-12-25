package com.syfe.finance.goal;

import com.syfe.finance.api.MoneyAmount;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A goal starts today in UTC when its start date is omitted. */
record CreateGoalRequest(@NotBlank @Pattern(regexp = "[^\\x00]*") String goalName,
                         @NotNull @MoneyAmount BigDecimal targetAmount,
                         @NotNull LocalDate targetDate, LocalDate startDate) {}
