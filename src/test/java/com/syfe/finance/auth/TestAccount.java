package com.syfe.finance.auth;

import com.syfe.finance.domain.AppUser;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/** Authenticated principal fixture for MVC tests without a database. */
public final class TestAccount {
    private TestAccount() {}

    /** Provides the same principal type that the login flow stores in the security context. */
    public static RequestPostProcessor account(long id) {
        var owner = new AppUser("alex@example.com", "encoded", "Alex", "1234567");
        ReflectionTestUtils.setField(owner, "id", id);
        var principal = new AccountPrincipal(owner);
        principal.eraseCredentials();
        return user(principal);
    }
}
