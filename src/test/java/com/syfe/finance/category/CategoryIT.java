package com.syfe.finance.category;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises the complete security, MVC and persistence stack on disposable PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
class CategoryIT {
    private static final String PATH = "/api/categories";
    private static final String CUSTOM = """
            {"name":"  Side Business  ","type":"INCOME"}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    private MockHttpSession registerAndLogin() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123","fullName":"Alex","phoneNumber":"+0123456789"}
                """.formatted(email))).andExpect(status().isCreated());
        var result = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content("""
                {"username":"%s","password":"ExamplePass123"}
                """.formatted(email))).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private long create(MockHttpSession session) throws Exception {
        var result = mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON).content(CUSTOM))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Side Business"))
                .andExpect(jsonPath("$.type").value("INCOME")).andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.isCustom").value(true)).andExpect(jsonPath("$.custom").value(true))
                .andExpect(jsonPath("$.user").doesNotExist()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    @Test
    void isolatesNamesAndDeletesOnlyTheOwnersCategory() throws Exception {
        var a = registerAndLogin();
        var b = registerAndLogin();
        create(a);
        mvc.perform(get(PATH).session(b)).andExpect(status().isOk()).andExpect(jsonPath("$.categories", hasSize(7)))
                .andExpect(jsonPath("$.categories[0].isCustom").value(false))
                .andExpect(jsonPath("$.categories[0].custom").value(false));
        mvc.perform(delete(PATH + "/{name}", "Side Business").session(b)).andExpect(status().isNotFound());
        long bId = create(b);
        mvc.perform(delete(PATH + "/{name}", "side BUSINESS").session(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Category deleted successfully"));
        mvc.perform(get(PATH).session(a)).andExpect(jsonPath("$.categories", hasSize(7)));
        mvc.perform(get(PATH).session(b)).andExpect(jsonPath("$.categories", hasSize(8)))
                .andExpect(jsonPath("$.categories[7].id").value(bId));
    }

    @Test
    void preventsDuplicateNamesAndProtectsDefaults() throws Exception {
        var session = registerAndLogin();
        create(session);
        for (String name : List.of("food", "SIDE business")) {
            mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON)
                            .content(CUSTOM.replace("Side Business", name).replace("INCOME", "EXPENSE")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        }
        mvc.perform(delete(PATH + "/sALary").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void validatesInputAndRejectsOwnerOverrides() throws Exception {
        var session = registerAndLogin();
        for (String body : List.of("{}", "{\"name\":\"  \",\"type\":\"INCOME\"}",
                "{\"name\":\"A\",\"type\":\"INVALID\"}", "{\"name\":123,\"type\":\"INCOME\"}",
                "{\"name\":\"A\",\"type\":\"INCOME\",\"userId\":42}")) {
            mvc.perform(post(PATH).session(session).contentType(APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        mvc.perform(post(PATH).contentType(APPLICATION_JSON).content(CUSTOM)).andExpect(status().isUnauthorized());
        mvc.perform(delete(PATH + "/Food")).andExpect(status().isUnauthorized());
    }

    @Test
    void preventsDeletionUntilTheFinalReferenceIsRemoved() throws Exception {
        var session = registerAndLogin();
        long id = create(session);
        jdbc.update("""
                insert into financial_transaction(user_id,category_id,amount,transaction_date)
                select user_id,id,10,current_date from category where id=?
                """, id);
        mvc.perform(delete(PATH + "/{name}", "Side Business").session(session))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        jdbc.update("""
                insert into monthly_category_summary(user_id,category_id,month_start,total_amount,transaction_count)
                select user_id,id,date '2024-01-01',10,1 from category where id=?
                """, id);
        jdbc.update("delete from financial_transaction where category_id=?", id);
        mvc.perform(delete(PATH + "/{name}", "Side Business").session(session))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Category is in use"));
        jdbc.update("delete from monthly_category_summary where category_id=?", id);
        mvc.perform(delete(PATH + "/{name}", "Side Business").session(session)).andExpect(status().isOk());
    }
}
