package com.syfe.finance.category;

import com.syfe.finance.domain.CategoryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** A custom category must be addressable by the single path segment used for deletion. */
record CreateCategoryRequest(
        @NotBlank
        @Pattern(regexp = "^(?!\\.{1,2}$)[^/\\\\;%\\p{Cc}]+$", message = "Use a name suitable for a URL path segment")
        String name,
        @NotNull CategoryType type) {
    CreateCategoryRequest {
        if (name != null) name = name.strip();
    }
}
