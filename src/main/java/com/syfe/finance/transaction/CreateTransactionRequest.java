package com.syfe.finance.transaction;

import com.syfe.finance.api.MoneyAmount;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The category determines the direction of the transaction. */
record CreateTransactionRequest(@NotNull @MoneyAmount BigDecimal amount,
                                @NotNull @PastOrPresent LocalDate date,
                                @NotBlank @Pattern(regexp = "[^\\x00]*") String category,
                                @Pattern(regexp = "[^\\x00]*") String description) {}
