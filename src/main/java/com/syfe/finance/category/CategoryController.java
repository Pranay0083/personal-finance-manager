package com.syfe.finance.category;

import com.syfe.finance.auth.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Category operations scoped to the authenticated session. */
@RestController
@RequestMapping("/api/categories")
class CategoryController {
    private final CategoryService service;

    CategoryController(CategoryService service) {
        this.service = service;
    }

    record Categories(List<CategoryResponse> categories) {}
    record Message(String message) {}

    @GetMapping
    Categories list(@AuthenticationPrincipal AccountPrincipal owner) {
        return new Categories(service.list(owner.userId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CategoryResponse create(@AuthenticationPrincipal AccountPrincipal owner,
                            @Valid @RequestBody CreateCategoryRequest request) {
        return service.create(owner.userId(), request);
    }

    @DeleteMapping("/{name}")
    Message delete(@AuthenticationPrincipal AccountPrincipal owner, @PathVariable @NotBlank String name) {
        service.delete(owner.userId(), name);
        return new Message("Category deleted successfully");
    }
}
