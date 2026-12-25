package com.syfe.finance.report;

import com.syfe.finance.auth.AccountPrincipal;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Calendar reports restricted to the current account. */
@RestController
@RequestMapping("/api/reports")
class ReportController {
    private static final String YEAR = "(?!0000)[0-9]{4}";
    private static final String YEAR_MESSAGE = "Use a four-digit year from 0001 through 9999";
    private final ReportService service;

    ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/monthly/{year}/{month}")
    ReportResponse monthly(@AuthenticationPrincipal AccountPrincipal owner,
                           @PathVariable @Pattern(regexp = YEAR, message = YEAR_MESSAGE) String year,
                           @PathVariable @Pattern(regexp = "0?[1-9]|1[0-2]", message = "Use a month from 1 through 12") String month) {
        return service.monthly(owner.userId(), Integer.parseInt(year), Integer.parseInt(month));
    }

    @GetMapping("/yearly/{year}")
    ReportResponse yearly(@AuthenticationPrincipal AccountPrincipal owner,
                          @PathVariable @Pattern(regexp = YEAR, message = YEAR_MESSAGE) String year) {
        return service.yearly(owner.userId(), Integer.parseInt(year));
    }
}
