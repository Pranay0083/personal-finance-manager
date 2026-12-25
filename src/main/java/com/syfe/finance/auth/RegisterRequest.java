package com.syfe.finance.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Registration input. Whitespace is significant in the password. */
record RegisterRequest(
        @NotBlank @Email String username,
        @NotBlank @Size(min = 8)
        @Pattern(regexp = "(?s)(?=.*\\p{L})(?=.*[0-9]).*", message = "Include a letter and a digit")
        String password,
        @NotBlank String fullName,
        @NotBlank @Pattern(regexp = "\\+?[0-9]{7,15}", message = "Use 7 to 15 digits and an optional leading +")
        String phoneNumber) {
    RegisterRequest {
        if (username != null) username = username.strip();
        if (fullName != null) fullName = fullName.strip();
        if (phoneNumber != null) phoneNumber = phoneNumber.strip();
    }

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
