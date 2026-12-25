package com.syfe.finance.transaction;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** PostgreSQL and authenticated HTTP checks against a disposable database. */
@SpringBootTest
@AutoConfigureMockMvc
class TransactionIT {
    private static final String PATH = "/api/transactions";
    private static final LocalDate DAY = LocalDate.of(2024, 1, 15);
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionService service;
    private MockHttpSession session;
    private long owner;

    @BeforeEach
    void setup() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        session = login(email);
        owner = jdbc.queryForObject("select id from app_user where username=?", Long.class, email);
    }

    private MockHttpSession login(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123","fullName":"Alex","phoneNumber":"+0123456789"}
                """.formatted(email))).andExpect(status().isCreated());
        var result = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123"}
                """.formatted(email))).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private long create(String category, String amount, String date) throws Exception {
        var result = mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON).content("""
                {"category":"%s","amount":%s,"date":"%s","description":"Original"}
                """.formatted(category, amount, date))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private void summary(String name, String total, int count) {
        var rows = jdbc.queryForList("""
                select total_amount, transaction_count from monthly_category_summary s
                join category c on s.category_id=c.id
                where s.user_id=? and c.name=? and s.month_start=date '2024-01-01'
                """, owner, name);
        if (count == 0) {
            assertThat(rows).isEmpty();
        } else {
            assertThat(rows).hasSize(1);
            assertThat((BigDecimal) rows.getFirst().get("total_amount")).isEqualByComparingTo(total);
            assertThat(rows.getFirst().get("transaction_count")).isEqualTo((long) count);
        }
    }

    @Test
    void appliesHistoricalCorrectionsAndDeletesFinalBucket() throws Exception {
        long id = create(" salary ", "12.34", "2024-01-15");
        long second = create("Salary", "10", "2024-01-20");
        summary("Salary", "22.34", 2);
        mvc.perform(put(PATH + "/" + id).session(session).contentType(APPLICATION_JSON)
                        .content("{\"date\":\"2024-02-01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.date").value("2024-01-15"))
                .andExpect(jsonPath("$.description").value("Original"));
        mvc.perform(put(PATH + "/" + id).session(session).contentType(APPLICATION_JSON)
                        .content("{\"amount\":11.11,\"description\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").value(nullValue()));
        summary("Salary", "21.11", 2);
        mvc.perform(put(PATH + "/" + id).session(session).contentType(APPLICATION_JSON)
                        .content("{\"category\":\"Food\",\"amount\":3.21,\"description\":\"Dinner\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("EXPENSE"));
        summary("Salary", "10", 1);
        summary("Food", "3.21", 1);
        for (long key : List.of(id, second)) {
            mvc.perform(delete(PATH + "/" + key).session(session)).andExpect(status().isOk());
        }
        summary("Food", "0", 0);
        summary("Salary", "0", 0);
        mvc.perform(delete(PATH + "/" + id).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void combinesFiltersAndOrdersDateTiesByDescendingId() throws Exception {
        long first = create("Salary", "100", "2024-01-15");
        long second = create("Food", "5", "2024-01-15");
        long third = create("Food", "10", "2024-02-01");
        long category = jdbc.queryForObject("select id from category where user_id=? and name='Salary'", Long.class, owner);
        mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.transactions[*].id").value(contains((int) third, (int) second, (int) first)));
        mvc.perform(get(PATH + "?startDate=2024-01-15&endDate=2024-01-15&type=INCOME&category=sALary&categoryId=" + category)
                        .session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.transactions", hasSize(1)))
                .andExpect(jsonPath("$.transactions[0].id").value(first));
        mvc.perform(get(PATH + "?category=Food&categoryId=" + category).session(session))
                .andExpect(jsonPath("$.transactions", hasSize(0)));
        for (String query : List.of("startDate=2024-02-01&endDate=2024-01-01", "categoryId=0", "type=OTHER",
                "startDate=2024-02-30")) {
            mvc.perform(get(PATH + "?" + query).session(session)).andExpect(status().isBadRequest());
        }
        summary("Food", "5", 1);
    }

    @Test
    void rejectsInvalidWritesWithoutChangingTotals() throws Exception {
        long id = create("Food", "10", "2024-01-15");
        for (String body : List.of("{}", "{\"amount\":null}", "{\"amount\":-1}", "{\"amount\":3.201}",
                "{\"category\":null}", "{\"category\":\"Unknown\"}", "{\"userId\":3}")) {
            mvc.perform(put(PATH + "/" + id).session(session).contentType(APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON)
                .content("{\"amount\":1,\"category\":\"Food\",\"date\":\"9999-01-01\"}")).andExpect(status().isBadRequest());
        summary("Food", "10", 1);
    }

    @Test
    void isolatesAccounts() throws Exception {
        long id = create("Food", "15", "2024-01-15");
        var other = login(UUID.randomUUID() + "@example.com");
        mvc.perform(get(PATH).session(other)).andExpect(jsonPath("$.transactions", hasSize(0)));
        mvc.perform(put(PATH + "/" + id).session(other).contentType(APPLICATION_JSON).content("{\"amount\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(PATH + "/" + id).session(other)).andExpect(status().isForbidden());
        summary("Food", "15", 1);
    }

    @Test
    void missingSummaryRollsBackFlushedLedgerChange() throws Exception {
        long id = create("Food", "20", "2024-01-15");
        jdbc.update("delete from monthly_category_summary where user_id=?", owner);
        var patch = new UpdateTransactionRequest();
        patch.amount = BigDecimal.TEN;
        assertThatThrownBy(() -> service.update(owner, id, patch)).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select amount from financial_transaction where id=?", BigDecimal.class, id))
                .isEqualByComparingTo("20");
    }

    @Test
    void serializesConcurrentInsertsAndOppositeCategoryMoves() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(6)) {
            var inserts = java.util.stream.IntStream.range(0, 12).mapToObj(i -> pool.submit(() -> {
                start.await();
                return service.create(owner, new CreateTransactionRequest(BigDecimal.ONE, DAY, "Food", null));
            })).toList();
            start.countDown();
            for (var insert : inserts) insert.get(10, TimeUnit.SECONDS);
            summary("Food", "12", 12);
            long salary = create("Salary", "50", "2024-01-15");
            long food = inserts.getFirst().get().id();
            var toFood = new UpdateTransactionRequest();
            toFood.category = "Food";
            var toSalary = new UpdateTransactionRequest();
            toSalary.category = "Salary";
            var a = pool.submit(() -> service.update(owner, salary, toFood));
            var b = pool.submit(() -> service.update(owner, food, toSalary));
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
            summary("Food", "61", 12);
            summary("Salary", "1", 1);
        }
    }
}
