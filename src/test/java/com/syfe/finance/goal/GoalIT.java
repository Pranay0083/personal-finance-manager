package com.syfe.finance.goal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Authenticated goal flows using a disposable PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
class GoalIT {
    private static final String PATH = "/api/goals";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean GoalHistoryRepository history;
    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);
    private final LocalDate target = today.plusYears(2);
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

    private long create(String start) throws Exception {
        String extra = start == null ? "" : ",\"startDate\":\"" + start + "\"";
        var result = mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON).content("""
                {"goalName":"Trip","targetAmount":300,"targetDate":"%s"%s}
                """.formatted(target, extra))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.startDate").value(start == null ? today.toString() : start)).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private long entry(String date, String category, int amount) throws Exception {
        var result = mvc.perform(post("/api/transactions").session(session).contentType(APPLICATION_JSON)
                .content("{\"date\":\"%s\",\"category\":\"%s\",\"amount\":%d}".formatted(date, category, amount)))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private int historySize(long id) {
        return jdbc.queryForObject("select count(*) from savings_goal_history where goal_id=?", Integer.class, id);
    }

    private void compareWithLedger(int expected) throws Exception {
        var result = mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.goals", hasSize(expected))).andReturn();
        for (JsonNode goal : json.readTree(result.getResponse().getContentAsByteArray()).get("goals")) {
            var net = jdbc.queryForObject("""
                    select coalesce(sum(case when c.type='INCOME' then t.amount else -t.amount end),0)
                    from financial_transaction t join category c on c.id=t.category_id
                    where t.user_id=? and t.transaction_date between ? and ?
                    """, BigDecimal.class, owner, LocalDate.parse(goal.get("startDate").asText()), today);
            assertThat(goal.get("currentProgress").decimalValue()).isEqualByComparingTo(net);
            assertThat(historySize(goal.get("id").asLong())).isOne();
        }
    }

    @Test
    void checksOverlappingPeriodsAndCorrectionsAgainstLedger() throws Exception {
        entry("2023-12-14", "Salary", 200);
        long expense = entry("2023-12-15", "Food", 50);
        entry("2023-12-31", "Rent", 10);
        long salary = entry("2024-01-01", "Salary", 160);
        entry("2024-02-29", "Food", 20);
        entry(today.toString(), "Salary", 20);
        long goal = create("2023-12-15");
        create("2023-12-15");
        create("2023-12-01");
        create("2024-01-01");
        create("2024-02-29");
        create(null);
        create(today.plusDays(1).toString());
        compareWithLedger(7);
        mvc.perform(get(PATH + "/" + goal).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentProgress").value(100.0))
                .andExpect(jsonPath("$.progressPercentage").value(33.33))
                .andExpect(jsonPath("$.remainingAmount").value(200.0));
        mvc.perform(put("/api/transactions/" + expense).session(session).contentType(APPLICATION_JSON)
                .content("{\"amount\":25}")).andExpect(status().isOk());
        mvc.perform(delete("/api/transactions/" + salary).session(session)).andExpect(status().isOk());
        compareWithLedger(7);
    }

    @Test
    void recordsOnlyTargetChangesAndPreservesLedgerOnDelete() throws Exception {
        long id = create(null);
        entry(today.toString(), "Salary", 100);
        String path = PATH + "/" + id;
        mvc.perform(put(path).session(session).contentType(APPLICATION_JSON).content("{\"targetAmount\":300.00}"))
                .andExpect(status().isOk());
        assertThat(historySize(id)).isOne();
        mvc.perform(put(path).session(session).contentType(APPLICATION_JSON).content("{\"targetAmount\":600}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.progressPercentage").value(16.67))
                .andExpect(jsonPath("$.remainingAmount").value(500.0));
        mvc.perform(put(path).session(session).contentType(APPLICATION_JSON)
                .content("{\"targetDate\":\"" + target.plusDays(1) + "\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.targetAmount").value(600.0));
        assertThat(historySize(id)).isEqualTo(3);
        assertThat(jdbc.queryForObject("""
                select count(*) from savings_goal_history where goal_id=? and event_type='UPDATED'
                and old_target_amount=600 and new_target_amount=600 and old_target_date=? and new_target_date=?
                """, Integer.class, id, target, target.plusDays(1))).isOne();
        mvc.perform(delete(path).session(session)).andExpect(status().isOk());
        assertThat(historySize(id)).isZero();
        mvc.perform(get(path).session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/transactions").session(session)).andExpect(jsonPath("$.transactions", hasSize(1)));
    }

    @Test
    void rejectsInvalidAndImmutableFields() throws Exception {
        String path = PATH + "/" + create(null);
        for (String input : List.of("{}", "{\"targetDate\":null}", "{\"targetAmount\":null}",
                "{\"targetAmount\":0}", "{\"targetAmount\":1.001}", "{\"goalName\":\"Other\"}",
                "{\"startDate\":\"2024-01-01\"}", "{\"targetDate\":\"" + today + "\"}")) {
            mvc.perform(put(path).session(session).contentType(APPLICATION_JSON).content(input))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON).content("""
                {"goalName":"Trip","targetAmount":10,"startDate":"%s","targetDate":"%s"}
                """.formatted(target, target))).andExpect(status().isBadRequest());
    }

    @Test
    void isolatesReadsAndWrites() throws Exception {
        long id = create(null);
        var other = account(UUID.randomUUID() + "@example.com");
        mvc.perform(get(PATH).session(other)).andExpect(jsonPath("$.goals", hasSize(0)));
        mvc.perform(get(PATH + "/" + id).session(other)).andExpect(status().isForbidden());
        mvc.perform(put(PATH + "/" + id).session(other).contentType(APPLICATION_JSON)
                .content("{\"targetAmount\":50}")).andExpect(status().isForbidden());
        mvc.perform(delete(PATH + "/" + id).session(other)).andExpect(status().isForbidden());
        assertThat(historySize(id)).isOne();
    }

    @Test
    void failedHistoryWriteRollsBackFlushedTarget() throws Exception {
        long id = create(null);
        doThrow(new IllegalStateException("simulated failure")).when(history).save(any());
        mvc.perform(put(PATH + "/" + id).session(session).contentType(APPLICATION_JSON)
                .content("{\"targetAmount\":900}")).andExpect(status().isInternalServerError());
        mvc.perform(get(PATH + "/" + id).session(session)).andExpect(jsonPath("$.targetAmount").value(300.0));
        assertThat(historySize(id)).isOne();
    }
}
