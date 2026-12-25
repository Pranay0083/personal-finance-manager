package com.syfe.finance.transaction;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.JsonNode;
import com.syfe.finance.api.MoneyAmount;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/** Distinguishes an omitted description from an explicit request to clear it. */
final class UpdateTransactionRequest {
    @JsonSetter(nulls = Nulls.FAIL)
    @MoneyAmount
    BigDecimal amount;

    @JsonSetter(nulls = Nulls.FAIL)
    @Pattern(regexp = "(?s)(?=.*\\S)[^\\x00]*", message = "Provide a category name")
    String category;

    @Pattern(regexp = "[^\\x00]*")
    private String description;
    private boolean descriptionPresent;
    private boolean datePresent;

    @JsonSetter("description")
    void setDescription(String value) {
        descriptionPresent = true;
        description = value;
    }

    @JsonSetter("date")
    void ignoreDate(JsonNode ignored) {
        datePresent = true;
    }

    @AssertTrue(message = "Supply at least one transaction field")
    boolean isUpdatePresent() {
        return datePresent || descriptionPresent || amount != null || category != null;
    }

    String descriptionOr(String original) {
        return descriptionPresent ? description : original;
    }
}
