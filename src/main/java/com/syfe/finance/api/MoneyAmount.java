package com.syfe.finance.api;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/** Validates supplied monetary amounts. Pair with NotNull for required fields. */
@Target({FIELD, PARAMETER, METHOD, RECORD_COMPONENT})
@Retention(RUNTIME)
@Constraint(validatedBy = {})
@Positive(message = "Must be greater than zero")
@Digits(integer = 17, fraction = 2, message = "Use at most 17 integer and 2 fractional digits")
public @interface MoneyAmount {
    String message() default "Invalid amount";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
