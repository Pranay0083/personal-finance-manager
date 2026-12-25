package com.syfe.finance.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Verifies the report API against independent ledger sums in disposable PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
class ReportIT {
    private static final String BASE = "/api/reports/";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    private MockHttpSession session;
    private long owner;

    @BeforeEach
    void setup() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        session = account(email);
        owner = jdbc.queryForObject("select id from app_user where username=?", Long.class, email);
    }

    private MockHttpSession account(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123","fullName":"Alex","phoneNumber":"+0123456789"}
                """.formatted(email))).andExpect(status().isCreated());
        var result = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123"}
                """.formatted(email))).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private long entry(String date, String category, String amount) throws Exception {
        var result = mvc.perform(post("/api/transactions").session(session).contentType(APPLICATION_JSON)
                .content("{\"date\":\"%s\",\"category\":\"%s\",\"amount\":%s}".formatted(date, category, amount)))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private JsonNode verifyReport(String path, String start, String end) throws Exception {
        var result = mvc.perform(get(BASE + path).session(session)).andExpect(status().isOk()).andReturn();
        var report = json.readTree(result.getResponse().getContentAsByteArray());
        var rows = jdbc.queryForList("""
                select c.name, c.type, sum(t.amount) as amount
                from financial_transaction t join category c on t.category_id = c.id
                where t.user_id = ? and t.transaction_date between ? and ?
                group by c.name, c.type
                """, owner, LocalDate.parse(start), LocalDate.parse(end));
        assertThat(report.get("totalIncome").size() + report.get("totalExpenses").size()).isEqualTo(rows.size());
        BigDecimal net = BigDecimal.ZERO;
        for (var row : rows) {
            boolean income = "INCOME".equals(row.get("type"));
            var totals = report.get(income ? "totalIncome" : "totalExpenses");
            var amount = (BigDecimal) row.get("amount");
            assertThat(totals.get((String) row.get("name")).decimalValue()).isEqualByComparingTo(amount);
            net = income ? net.add(amount) : net.subtract(amount);
        }
        assertThat(report.get("netSavings").decimalValue()).isEqualByComparingTo(net);
        return report;
    }

    @Test
    void groupsLeapDayAndYearBoundariesAndReflectsCorrections() throws Exception {
        mvc.perform(post("/api/categories").session(session).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Side Business\",\"type\":\"INCOME\"}")).andExpect(status().isCreated());
        entry("2023-12-31", "Salary", "888");
        entry("2024-01-01", "Salary", "100.25");
        long id = entry("2024-02-29", "Food", "50.10");
        entry("2024-02-01", "Food", "2.05");
        entry("2024-02-29", "Side Business", "12.01");
        entry("2024-12-31", "Salary", "75.13");
        entry("2025-01-01", "Rent", "999");
        var month = verifyReport("monthly/2024/02", "2024-02-01", "2024-02-29");
        assertThat(month.get("month").asInt()).isEqualTo(2);
        assertThat(month.get("netSavings").decimalValue()).isEqualByComparingTo("-40.14");
        var year = verifyReport("yearly/2024", "2024-01-01", "2024-12-31");
        assertThat(year.has("month")).isFalse();
        assertThat(year.get("year").asInt()).isEqualTo(2024);
        assertThat(year.at("/totalIncome/Salary").decimalValue()).isEqualByComparingTo("175.38");

        mvc.perform(put("/api/transactions/" + id).session(session).contentType(APPLICATION_JSON)
                .content("{\"category\":\"Salary\",\"amount\":100.01}")).andExpect(status().isOk());
        verifyReport("monthly/2024/2", "2024-02-01", "2024-02-29");
        verifyReport("yearly/2024", "2024-01-01", "2024-12-31");
        mvc.perform(delete("/api/transactions/" + id).session(session)).andExpect(status().isOk());
        verifyReport("monthly/2024/2", "2024-02-01", "2024-02-29");
        verifyReport("yearly/2024", "2024-01-01", "2024-12-31");
    }

    @Test
    void emptyPeriodsAndOtherAccountsReturnEmptyMaps() throws Exception {
        entry("2024-01-01", "Salary", "50");
        var other = account(UUID.randomUUID() + "@example.com");
        for (String path : List.of("monthly/2024/1", "yearly/2024")) {
            mvc.perform(get(BASE + path)).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + path).session(other)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalIncome").isMap()).andExpect(jsonPath("$.totalIncome").isEmpty())
                    .andExpect(jsonPath("$.totalExpenses").isMap()).andExpect(jsonPath("$.totalExpenses").isEmpty())
                    .andExpect(jsonPath("$.netSavings").value(0.0));
        }
        verifyReport("monthly/2024/12", "2024-12-01", "2024-12-31");
        verifyReport("yearly/2023", "2023-01-01", "2023-12-31");
    }

    @Test
    void validatesCalendarPeriods() throws Exception {
        for (String path : List.of("monthly/2024/0", "monthly/2024/13", "monthly/2024/feb", "monthly/0000/1",
                "yearly/202", "yearly/0000", "yearly/10000", "yearly/-123")) {
            mvc.perform(get(BASE + path).session(session)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        for (String path : List.of("monthly/9999/12", "yearly/0001", "yearly/9999")) {
            mvc.perform(get(BASE + path).session(session)).andExpect(status().isOk());
        }
    }
}
