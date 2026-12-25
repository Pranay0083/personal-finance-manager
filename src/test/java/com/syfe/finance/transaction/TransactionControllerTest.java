package com.syfe.finance.transaction;

import com.syfe.finance.domain.CategoryType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.syfe.finance.auth.TestAccount.account;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {
    private static final String PATH = "/api/transactions";
    @Autowired MockMvc mvc;
    @MockitoBean TransactionService service;
    private final LocalDate day = LocalDate.of(2024, 1, 15);
    private final TransactionResponse row = new TransactionResponse(8, BigDecimal.TEN, day, "Food", "Lunch", CategoryType.EXPENSE);

    @Test
    void forwardsCombinedFiltersAndUsesTheSessionOwner() throws Exception {
        var filter = new TransactionFilter(day, day, 3L, "Food", CategoryType.EXPENSE);
        when(service.list(7, filter)).thenReturn(List.of(row));
        mvc.perform(get(PATH).with(account(7)).param("categoryId", "3").param("category", "Food")
                        .param("type", "EXPENSE").param("startDate", day.toString()).param("endDate", day.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.transactions[0].id").value(8));
    }

    @Test
    void acceptsDateOnlyPatchWithoutChangingEntryAndRoutesDeletion() throws Exception {
        when(service.create(eq(7L), any())).thenReturn(row);
        when(service.update(eq(7L), eq(8L), any())).thenAnswer(call -> {
            UpdateTransactionRequest patch = call.getArgument(2);
            assertThat(patch.isUpdatePresent()).isTrue();
            assertThat(patch.descriptionOr("Lunch")).isEqualTo("Lunch");
            return row;
        });
        mvc.perform(post(PATH).with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                .content("{\"category\":\"Food\",\"amount\":10,\"date\":\"2024-01-15\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(8));
        mvc.perform(put(PATH + "/8").with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                .content("{\"date\":\"2024-01-20\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2024-01-15"));
        mvc.perform(delete(PATH + "/8").with(account(7)).with(csrf()))
                .andExpect(jsonPath("$.message").value("Transaction deleted successfully"));
        verify(service).delete(7, 8);
    }
}
