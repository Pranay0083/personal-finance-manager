package com.syfe.finance.transaction;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.category.CategoryRepository;
import com.syfe.finance.domain.Category;
import com.syfe.finance.domain.FinancialTransaction;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Coordinates owner-scoped ledger changes and their monthly contributions. */
@Service
@Transactional
class TransactionService {
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "transactionDate", "id");

    private final TransactionRepository ledger;
    private final CategoryRepository categories;
    private final SummaryUpdater summaries;

    TransactionService(TransactionRepository ledger, CategoryRepository categories, SummaryUpdater summaries) {
        this.ledger = ledger;
        this.categories = categories;
        this.summaries = summaries;
    }

    @Transactional(readOnly = true)
    List<TransactionResponse> list(long owner, TransactionFilter filter) {
        return ledger.findAll(filter.ownedBy(owner), NEWEST_FIRST).stream().map(TransactionResponse::from).toList();
    }

    TransactionResponse create(long owner, CreateTransactionRequest input) {
        var category = categories.lockByOwnerAndName(owner, input.category().strip())
                .orElseThrow(TransactionService::invalidCategory);
        var entry = ledger.saveAndFlush(new FinancialTransaction(category.getUser(), category,
                input.amount(), input.date(), input.description()));
        summaries.add(LedgerEntry.snapshot(entry));
        return TransactionResponse.from(entry);
    }

    TransactionResponse update(long owner, long id, UpdateTransactionRequest input) {
        var entry = lockEntry(owner, id);
        var before = LedgerEntry.snapshot(entry);
        var amount = input.amount == null ? entry.getAmount() : input.amount;
        var category = entry.getCategory();
        if (input.category != null || amount.compareTo(before.amount()) != 0) {
            long target = input.category == null ? before.category()
                    : categories.findOwnedId(owner, input.category.strip()).orElseThrow(TransactionService::invalidCategory);
            category = lockCategories(owner, before.category(), target);
        }
        entry.revise(category, amount, input.descriptionOr(entry.getDescription()));
        ledger.flush();
        summaries.change(before, LedgerEntry.snapshot(entry));
        return TransactionResponse.from(entry);
    }

    void delete(long owner, long id) {
        var entry = lockEntry(owner, id);
        var before = LedgerEntry.snapshot(entry);
        lockCategories(owner, before.category(), before.category());
        ledger.delete(entry);
        ledger.flush();
        summaries.remove(before);
    }

    private FinancialTransaction lockEntry(long owner, long id) {
        return ledger.findByIdAndUserId(id, owner).orElseThrow(() -> ledger.existsById(id)
                ? new ApiException(FORBIDDEN, "Access denied")
                : new ApiException(NOT_FOUND, "Transaction not found"));
    }

    private Category lockCategories(long owner, long original, long target) {
        var ids = original == target ? List.of(original) : List.of(original, target);
        var locked = categories.lockOwnedInOrder(owner, ids);
        if (locked.size() != ids.size()) throw invalidCategory();
        return locked.stream().filter(c -> c.getId() == target).findFirst().orElseThrow(TransactionService::invalidCategory);
    }

    private static ApiException invalidCategory() {
        return ApiException.invalid("category", "Choose an available category");
    }
}
