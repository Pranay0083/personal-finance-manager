package com.syfe.finance.transaction;

import com.syfe.finance.auth.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** HTTP operations on the authenticated account's ledger. */
@RestController
@RequestMapping("/api/transactions")
class TransactionController {
    private final TransactionService service;

    TransactionController(TransactionService service) {
        this.service = service;
    }

    record Transactions(List<TransactionResponse> transactions) {}
    record Message(String message) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TransactionResponse create(@AuthenticationPrincipal AccountPrincipal owner,
                               @Valid @RequestBody CreateTransactionRequest input) {
        return service.create(owner.userId(), input);
    }

    @GetMapping
    Transactions list(@AuthenticationPrincipal AccountPrincipal owner, @Valid @ModelAttribute TransactionFilter filter) {
        return new Transactions(service.list(owner.userId(), filter));
    }

    @PutMapping("/{id}")
    TransactionResponse update(@AuthenticationPrincipal AccountPrincipal owner, @Positive @PathVariable long id,
                               @Valid @RequestBody UpdateTransactionRequest input) {
        return service.update(owner.userId(), id, input);
    }

    @DeleteMapping("/{id}")
    Message delete(@AuthenticationPrincipal AccountPrincipal owner, @Positive @PathVariable long id) {
        service.delete(owner.userId(), id);
        return new Message("Transaction deleted successfully");
    }
}
