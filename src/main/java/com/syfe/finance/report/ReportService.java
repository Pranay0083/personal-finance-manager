package com.syfe.finance.report;

import com.syfe.finance.domain.CategoryType;
import com.syfe.finance.transaction.SummaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;

/** Builds reports from one grouped summary query per request. */
@Service
@Transactional(readOnly = true)
class ReportService {
    private final SummaryRepository summaries;

    ReportService(SummaryRepository summaries) {
        this.summaries = summaries;
    }

    ReportResponse monthly(long owner, int year, int month) {
        var start = LocalDate.of(year, month, 1);
        return report(owner, start, start.plusMonths(1), month);
    }

    ReportResponse yearly(long owner, int year) {
        var start = LocalDate.of(year, 1, 1);
        return report(owner, start, start.plusYears(1), null);
    }

    private ReportResponse report(long owner, LocalDate start, LocalDate endExclusive, Integer month) {
        var income = new LinkedHashMap<String, BigDecimal>();
        var expenses = new LinkedHashMap<String, BigDecimal>();
        var net = BigDecimal.ZERO.setScale(2);
        for (var total : summaries.totalsByCategory(owner, start, endExclusive)) {
            if (total.type() == CategoryType.INCOME) {
                income.put(total.name(), total.amount());
                net = net.add(total.amount());
            } else {
                expenses.put(total.name(), total.amount());
                net = net.subtract(total.amount());
            }
        }
        return new ReportResponse(month, start.getYear(), income, expenses, net);
    }
}
