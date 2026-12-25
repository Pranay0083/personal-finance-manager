package com.syfe.finance.auth;

import com.syfe.finance.domain.AppUser;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/** Authenticated identity. Spring erases the password hash after credential verification. */
public final class AccountPrincipal extends User {
    private final long userId;

    AccountPrincipal(AppUser user) {
        super(user.getUsername(), user.getPasswordHash(), AuthorityUtils.createAuthorityList("ROLE_USER"));
        this.userId = user.getId();
    }

    /** @return the trusted owner ID for all private data access */
    public long userId() {
        return userId;
    }
}
