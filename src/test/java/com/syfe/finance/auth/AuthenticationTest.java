package com.syfe.finance.auth;

import com.syfe.finance.api.RequestConfiguration;
import com.syfe.finance.category.CategoryRepository;
import com.syfe.finance.category.CategoryService;
import com.syfe.finance.domain.AppUser;
import com.syfe.finance.domain.Category;
import com.syfe.finance.domain.CategoryType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import({RequestConfiguration.class, SecurityConfiguration.class, RegistrationService.class,
        CategoryService.class, AccountDetailsService.class, SessionService.class})
class AuthenticationTest {
    static final String LOGIN = """
            {"username":"alex@example.com","password":"ExamplePass123"}
            """;
    static final String REGISTER = """
            {"username":" alex@example.com ","password":"ExamplePass123",
             "fullName":" Alex Patel ","phoneNumber":"+0123456789"}
            """;

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean UserRepository users;
    @MockitoBean CategoryRepository categories;

    @Test
    void createsProtectedDefaultsAndHashesPassword() throws Exception {
        when(users.save(any())).thenAnswer(call -> {
            AppUser saved = call.getArgument(0);
            assertThat(saved.getUsername()).isEqualTo("alex@example.com");
            assertThat(saved.getFullName()).isEqualTo("Alex Patel");
            assertThat(encoder.matches("ExamplePass123", saved.getPasswordHash())).isTrue();
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        when(categories.saveAll(any())).thenAnswer(call -> {
            List<Category> defaults = call.getArgument(0);
            assertThat(defaults).extracting(Category::getName).containsExactly("Salary", "Food", "Rent",
                    "Transportation", "Entertainment", "Healthcare", "Utilities");
            assertThat(defaults).allSatisfy(c -> {
                assertThat(c.isCustom()).isFalse();
                assertThat(c.getUser().getId()).isEqualTo(42L);
                assertThat(c.getType()).isEqualTo(c.getName().equals("Salary") ? CategoryType.INCOME : CategoryType.EXPENSE);
            });
            return defaults;
        });
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.userId").value(42))
                .andExpect(jsonPath("$.password").doesNotExist());
        verify(categories).saveAll(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"alex@example.com", "ExamplePass123", "Alex Patel", "+0123456789"})
    void rejectsInvalidRegistration(String value) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(APPLICATION_JSON).content(REGISTER.replace(value, "")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(users, categories);
    }

    @Test
    void loginPersistsOnlyTheAuthenticatedIdentityAndLogoutInvalidatesIt() throws Exception {
        var user = new AppUser("alex@example.com", encoder.encode("ExamplePass123"), "Alex", "1234567");
        ReflectionTestUtils.setField(user, "id", 7L);
        when(users.findByUsernameIgnoreCase("alex@example.com")).thenReturn(Optional.of(user));
        var result = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Login successful")).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        var context = (SecurityContext) session.getAttribute(SPRING_SECURITY_CONTEXT_KEY);
        var principal = (AccountPrincipal) context.getAuthentication().getPrincipal();
        assertThat(principal.userId()).isEqualTo(7);
        assertThat(principal.getPassword()).isNull();
        assertThat(context.getAuthentication().getCredentials()).isNull();

        mvc.perform(post("/api/auth/logout").session(session).header("Origin", "https://other.example"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/auth/logout").session(session).header("Origin", "http://localhost"))
                .andExpect(status().isOk()).andExpect(cookie().maxAge("JSESSIONID", 0));
        assertThat(session.isInvalid()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/transactions", "/api/goals", "/api/reports/yearly/2024",
            "/api/auth/register", "/api/auth/login"})
    void anonymousReadsReturnJson(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void unknownLoginAndAnonymousLogoutReturnUnauthorized() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Authentication failed"));
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsCrossSiteAndOpaqueOrigins() throws Exception {
        mvc.perform(post("/api/auth/login").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/register").header("Origin", "null"))
                .andExpect(status().isForbidden());
    }
}
