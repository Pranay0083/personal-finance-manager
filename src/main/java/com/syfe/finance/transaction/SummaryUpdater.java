package com.syfe.finance.transaction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Applies deltas only inside the transaction that holds both category locks. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class SummaryUpdater {
    private final SummaryRepository summaries;

    SummaryUpdater(SummaryRepository summaries) {
        this.summaries = summaries;
    }

    void add(LedgerEntry entry) {
        requireOne(summaries.add(entry));
    }

    void remove(LedgerEntry entry) {
        requireOne(summaries.remove(entry));
    }

    void change(LedgerEntry before, LedgerEntry after) {
        if (before.category() != after.category()) {
            remove(before);
            add(after);
        } else {
            var difference = after.amount().subtract(before.amount());
            if (difference.signum() != 0) requireOne(summaries.adjust(before, difference));
        }
    }

    private void requireOne(int count) {
        if (count != 1) throw new IllegalStateException("Monthly summary is inconsistent with the ledger");
    }
}
