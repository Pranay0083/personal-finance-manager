package com.syfe.finance.auth;

import jakarta.validation.constraints.NotBlank;

/** Credentials submitted for a session. */
record LoginRequest(@NotBlank String username, @NotBlank String password) {
    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
