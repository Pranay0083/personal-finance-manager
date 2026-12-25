package com.syfe.finance.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RequestValidationTest.Probe.class)
@Import({RequestConfiguration.class, RequestValidationTest.Probe.class})
@AutoConfigureMockMvc(addFilters = false)
class RequestValidationTest {
    @Autowired MockMvc mvc;

    record Input(@NotNull @MoneyAmount BigDecimal amount, @NotNull @PastOrPresent LocalDate date) {}

    @RestController
    static class Probe {
        @PostMapping("/probe")
        Input validate(@Valid @RequestBody Input body) {
            return body;
        }

        @GetMapping("/probe/{id}")
        long id(@PathVariable @Positive long id) {
            return id;
        }

        @GetMapping("/failure/{kind}")
        void fail(@PathVariable String kind) {
            throw switch (kind) {
                case "login" -> new BadCredentialsException("sensitive");
                case "owner" -> new AccessDeniedException("sensitive");
                case "missing" -> new ApiException(HttpStatus.NOT_FOUND, "Goal not found");
                case "internal" -> new IllegalStateException("sensitive");
                default -> new DataIntegrityViolationException("sensitive",
                        new ConstraintViolationException("sensitive", new SQLException(), kind));
            };
        }
    }

    @Test
    void acceptsLeapDayAndMaximumPrecision() throws Exception {
        mvc.perform(post("/probe").contentType(APPLICATION_JSON)
                        .content("{\"amount\":99999999999999999.99,\"date\":\"2024-02-29\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.date").value("2024-02-29"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "100000000000000000", "null"})
    void returnsNamedValidationErrors(String amount) throws Exception {
        mvc.perform(post("/probe").contentType(APPLICATION_JSON)
                        .content("{\"amount\":" + amount + ",\"date\":\"9999-12-31\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.amount").isNotEmpty()).andExpect(jsonPath("$.fields.date").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"userId\":1}", "{\"amount\":1,\"amount\":2}", "{} {}",
            "{\"amount\":\"1\",\"date\":\"2024-01-01\"}", "{\"date\":\"2024-02-30\"}",
            "{\"date\":[2024,1,2]}", "{\"date\":\"2024-01-01T00:00:00\"}"})
    void rejectsInvalidJsonAndUnexpectedFields(String body) throws Exception {
        mvc.perform(post("/probe").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields").isEmpty());
    }

    @Test
    void validatesPathParameters() throws Exception {
        mvc.perform(get("/probe/0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.id").isNotEmpty());
        mvc.perform(get("/probe/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({"login,401,UNAUTHORIZED", "owner,403,FORBIDDEN", "missing,404,NOT_FOUND",
            "uq_user_email,409,CONFLICT", "uq_category_owner_name,409,CONFLICT",
            "fk_transaction_owned_category,400,VALIDATION_ERROR", "fk_summary_owned_category,400,VALIDATION_ERROR",
            "ck_goal_period,400,VALIDATION_ERROR", "unknown_constraint,500,INTERNAL_SERVER_ERROR",
            "internal,500,INTERNAL_SERVER_ERROR"})
    void mapsErrorsWithoutLeakingDetails(String name, int statusCode, String code) throws Exception {
        mvc.perform(get("/failure/" + name)).andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.fields").isMap()).andExpect(content().string(not(containsString("sensitive"))));
    }
}
