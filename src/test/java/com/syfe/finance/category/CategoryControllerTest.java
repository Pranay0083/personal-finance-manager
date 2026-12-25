package com.syfe.finance.category;

import com.syfe.finance.domain.CategoryType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.syfe.finance.auth.TestAccount.account;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CategoryController.class)
class CategoryControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean CategoryService service;

    @Test
    void exposesBothFlagsAndDecodesNamesForDeletion() throws Exception {
        var response = new CategoryResponse(9, "Side Business", CategoryType.INCOME, true);
        when(service.list(7)).thenReturn(List.of(response));
        when(service.create(7, new CreateCategoryRequest("Side Business", CategoryType.INCOME))).thenReturn(response);
        mvc.perform(post("/api/categories").with(account(7)).with(csrf()).contentType(APPLICATION_JSON)
                        .content("{\"name\":\" Side Business \",\"type\":\"INCOME\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.custom").value(true))
                .andExpect(jsonPath("$.isCustom").value(true));
        mvc.perform(get("/api/categories").with(account(7)))
                .andExpect(jsonPath("$.categories[0].id").value(9));
        mvc.perform(delete("/api/categories/{name}", "Side Business").with(account(7)).with(csrf()))
                .andExpect(jsonPath("$.message").value("Category deleted successfully"));
        verify(service).delete(7, "Side Business");
    }
}
