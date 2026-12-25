package com.syfe.finance.report;

import com.syfe.finance.transaction.SummaryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static com.syfe.finance.auth.TestAccount.account;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReportController.class)
@Import(ReportService.class)
class ReportControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean SummaryRepository summaries;

    @Test
    void emptyPeriodsEmitIntegerZeroAndOnlyMonthlyReportsIncludeMonth() throws Exception {
        mvc.perform(get("/api/reports/monthly/2024/02").with(account(7)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.month").value(2))
                .andExpect(content().string(containsString("\"netSavings\":0}")));
        mvc.perform(get("/api/reports/yearly/2024").with(account(7)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.month").doesNotExist())
                .andExpect(content().string(containsString("\"netSavings\":0}")));
        verify(summaries).totalsByCategory(7, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1));
        verify(summaries).totalsByCategory(7, LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1));
    }
}
