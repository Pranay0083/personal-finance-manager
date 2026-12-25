package com.syfe.finance.goal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.syfe.finance.auth.TestAccount.account;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GoalController.class)
class GoalControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GoalService service;
    private static final String PATH = "/api/goals";

    private GoalResponse goal(String net) {
        var row = new GoalProgressRepository.Row(42, "Trip", new BigDecimal("1000.00"),
                LocalDate.of(2030, 1, 1), LocalDate.of(2024, 1, 1), new BigDecimal(net));
        return new GoalProgressCalculator().calculate(row);
    }

    @ParameterizedTest
    @CsvSource({"0.00,0,0.0", "655.00,655.00,65.5", "500.00,500.00,50.0", "603.30,603.30,60.33",
            "-100.00,-100.00,-10.0", "1000.00,1000.00,100.0"})
    void preservesAssignmentNumberFormats(String net, String current, String percent) throws Exception {
        when(service.get(7, 42)).thenReturn(goal(net));
        mvc.perform(get(PATH + "/42").with(account(7))).andExpect(status().isOk())
                .andExpect(content().string(containsString("\"currentProgress\":" + current + ",")))
                .andExpect(content().string(containsString("\"progressPercentage\":" + percent + ",")));
    }

    @Test
    void wrapsListAndRoutesWritesToSessionOwner() throws Exception {
        var row = goal("0");
        when(service.list(7)).thenReturn(List.of(row));
        when(service.create(eq(7L), any())).thenReturn(row);
        when(service.update(eq(7L), eq(42L), any())).thenReturn(row);
        mvc.perform(post(PATH).with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                .content("{\"goalName\":\"Trip\",\"targetAmount\":1000,\"targetDate\":\"2030-01-01\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(42));
        mvc.perform(get(PATH).with(account(7))).andExpect(jsonPath("$.goals[0].id").value(42));
        mvc.perform(put(PATH + "/42").with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                .content("{\"targetAmount\":1000}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingAmount").value(1000.0));
        mvc.perform(delete(PATH + "/42").with(account(7)).with(csrf()))
                .andExpect(jsonPath("$.message").value("Goal deleted successfully"));
        verify(service).delete(7, 42);
    }

    @Test
    void rejectsEmptyPatchAndInvalidIdBeforeAccessingService() throws Exception {
        mvc.perform(put(PATH + "/42").with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(get(PATH + "/0").with(account(7))).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
