package com.syfe.finance.category;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.syfe.finance.domain.Category;
import com.syfe.finance.domain.CategoryType;

/** Includes the two flag spellings required by the assignment and its test client. */
record CategoryResponse(long id, String name, CategoryType type, boolean custom) {
    static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getType(), category.isCustom());
    }

    @JsonProperty("isCustom")
    boolean customFlag() {
        return custom;
    }
}
