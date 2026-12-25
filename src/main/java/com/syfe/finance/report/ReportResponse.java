package com.syfe.finance.report;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.Map;

/** A calendar report. Only monthly reports include the month field. */
record ReportResponse(@JsonInclude(JsonInclude.Include.NON_NULL) Integer month, int year,
                      Map<String, BigDecimal> totalIncome, Map<String, BigDecimal> totalExpenses,
                      BigDecimal netSavings) {
    ReportResponse {
        // Keep the same zero representation as goal progress.
        if (netSavings.signum() == 0) netSavings = BigDecimal.ZERO;
    }
}
