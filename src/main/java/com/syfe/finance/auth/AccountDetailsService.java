package com.syfe.finance.auth;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads the identity used by Spring Security's credential provider. */
@Service
class AccountDetailsService implements UserDetailsService {
    private final UserRepository users;

    AccountDetailsService(UserRepository users) {
        this.users = users;
    }

    /** Loads an account by trimmed, case-insensitive email. */
    @Override
    public AccountPrincipal loadUserByUsername(String username) {
        return users.findByUsernameIgnoreCase(username.strip())
                .map(AccountPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("Authentication failed"));
    }
}
