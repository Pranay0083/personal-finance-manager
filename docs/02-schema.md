# PostgreSQL schema and ER diagram

Stage 2 · Option B · Performance-oriented design for the [approved requirements](01-requirements.md)

Reports read stored monthly totals. Every financial write updates the affected totals in the same database transaction. Goal history records changes to the target. Financial progress comes from the ledger and monthly totals.

Each user has a private ledger. Registration creates the account and its seven default categories in one database transaction. Everyone sees the same defaults, but their IDs belong to individual accounts. This costs seven rows per account and lets PostgreSQL enforce the same ownership and name rules for every category.

## Entity relationships

```mermaid
erDiagram
    app_user ||--|{ category : owns
    app_user ||--o{ financial_transaction : records
    app_user ||--o{ savings_goal : sets
    category ||--o{ financial_transaction : classifies

    app_user ||--o{ monthly_category_summary : owns
    category ||--o{ monthly_category_summary : summarizes
    savings_goal ||--|{ savings_goal_history : records

    app_user {
        bigint id PK
        text username
        text password_hash
        text full_name
        text phone_number
    }
    category {
        bigint id PK
        bigint user_id FK
        text name
        text type
        boolean is_custom
    }
    financial_transaction {
        bigint id PK
        bigint user_id FK
        bigint category_id FK
        numeric amount
        date transaction_date
        text description
    }
    savings_goal {
        bigint id PK
        bigint user_id FK
        text goal_name
        numeric target_amount
        date start_date
        date target_date
    }
    monthly_category_summary {
        bigint id PK
        bigint user_id FK
        bigint category_id FK
        date month_start
        numeric total_amount
        bigint transaction_count
        timestamptz updated_at
    }
    savings_goal_history {
        bigint id PK
        bigint goal_id FK
        text event_type
        numeric old_target_amount
        numeric new_target_amount
        date old_target_date
        date new_target_date
        timestamptz created_at
    }
```

Every primary key is a database-generated BIGINT identity. All fields are required except description and the two old target fields on goal creation. Each user_id references app_user.id. Foreign keys restrict deletion except for goal history, which cascades on goal deletion. Account deletion is outside the API.

## Storage and validation

| Table | Database constraints | Application responsibilities |
| --- | --- | --- |
| app_user | Unique index on lower(username). Require trimmed, nonblank username, full name and phone number, and a nonempty hash. | Trim and validate email, validate phone and password, store only the password hash. Preserve the phone's leading plus sign and zeros. |
| category | Require a trimmed, nonblank name. Unique index on (user_id, lower(name)). Restrict type to INCOME or EXPENSE. Unique (user_id, id) supports the composite reference below. | Seed Salary as income and Food, Rent, Transportation, Entertainment, Healthcare and Utilities as expenses. Mark defaults with is_custom=false. Allow only custom creation and deletion. Never allow edits. |
| financial_transaction | Require positive, finite NUMERIC(19,2) amount. Foreign key (user_id, category_id) references category(user_id, id) with ON DELETE RESTRICT. | Resolve category by name within the signed-in account. Reject future dates at creation. Ignore the date field on update. Derive type from the category, including after reassignment. |
| savings_goal | Require nonblank goal_name, positive finite NUMERIC(19,2) target_amount and start_date < target_date. | Default start_date to today in UTC. Require a future target on creation or when changing that date. Only target amount and target date can change. |
| monthly_category_summary | Unique (user_id, month_start, category_id). Require the first day of the month, a positive finite NUMERIC(38,2) total and a positive count. The same composite category foreign key as financial_transaction prevents cross-account references. | Maintain one row per nonempty category and month. Store positive totals for both types. Apply the sign when calculating savings. |
| savings_goal_history | goal_id references savings_goal.id ON DELETE CASCADE. Require CREATED with both old fields null or UPDATED with both old fields present and at least one value changed. Use positive finite NUMERIC(19,2) amounts. | Save complete before and after targets, including the unchanged field for a partial update. Scope reads through the parent goal's owner. |

Validate money before persistence to prevent PostgreSQL rounding inputs with more than two decimal places. Allow up to 17 integer digits. Treat all amounts within an account as one implicit currency. The assignment has no currency selection or conversion.

Use a UTC clock for rules that depend on today. An existing goal remains valid when its deadline passes. Store calendar dates as DATE without time components.

## Ownership and deletion

- Take user_id from the authenticated session. Scope all lists, lookups, writes and aggregates to that ID. For ID-based access, distinguish a forbidden record (403) from a missing one (404) without returning another user's data. Resolve category names only within the account.
- A transaction for user 12 cannot reference a category owned by user 19. The composite foreign key rejects that pair even if both IDs exist independently.
- Delete custom categories only with a matching owner and is_custom=true. Return 403 for defaults and 400 for categories still in use. The foreign key protects against concurrent transaction creation. Map unique conflicts to 409.
- Physically delete transactions and goals. Removing the last transaction releases its category for deletion. Deleting a goal leaves transactions untouched.

## Query design

| Additional index | Purpose |
| --- | --- |
| financial_transaction (user_id, transaction_date DESC, id DESC) | Newest-first listing, inclusive date filters and partial-month goal calculations |
| financial_transaction (user_id, category_id, transaction_date DESC, id DESC) | Category filtering and reference checks during deletion |
| savings_goal (user_id, id) | List an account's goals |
| monthly_category_summary (user_id, category_id) | Check category references on deletion |
| savings_goal_history (goal_id, id DESC) | Retrieve changes in reverse insertion order |

The summary's unique index starts with user_id and month_start to support both report queries without a separate period index.

## Maintaining monthly totals

Use the transaction date to choose the month, even for backdated entries. The ledger is authoritative. The service applies the following changes in the same PostgreSQL transaction as the ledger write.

| Ledger change | Summary change |
| --- | --- |
| Create | Insert the first total with count 1 or atomically add the amount and increment the count on conflict. |
| Edit amount only | Add new amount minus old amount. Keep the count unchanged. |
| Change category, with or without a new amount | Remove the old amount and one entry from the original category. Add the new amount and one entry to the new category. |
| Edit description only | Leave totals untouched. |
| Delete | Subtract the old amount and decrement the count. If this was the last entry, delete the summary row directly. |

Lock the existing ledger row before editing or deleting it. When touching multiple categories, acquire locks on their category rows in ascending ID order before applying deltas. Update timestamps on every changed summary. If a required summary is missing or any write fails, roll back the entire operation. Reconcile by comparing summaries against ledger sums and counts grouped by owner, month and category. Rebuild affected periods from the ledger with writes to those categories paused.

A monthly report reads one account and month. A yearly report sums those rows by category across the requested calendar year. Join categories for names and types. Net savings equals income minus expenses. Empty periods return empty groups and zero savings. No scheduled month-end job is required.

## Goal history and progress

Create the first history row with the goal. Lock the goal before changing either target field and append one history row per actual change in the same database transaction. Skip no-op updates. Deleting the goal removes its history. No new public endpoint is proposed.

Financial entries never create per-goal history rows. For a goal starting mid-month, sum ledger entries from its start date up to the next month boundary, then use summaries for subsequent months through today. For a first-of-month start, use summaries throughout. Future transactions are prohibited. Return zero for future starts or no activity. Use a single query snapshot for both portions and batch the calculation for goal lists.

For example, a March 15 goal excludes March 14. A March 20 expense updates the March report and affects the goal through the ledger. April expenses affect the same goal through April's summary. Neither portion counts an entry twice.

Compute percentage as 100 × net savings / target, rounded half up to two decimal places. Remaining amount is max(target − net savings, 0). Overlapping goals count activity independently. A timeline reconstructed from the ledger reflects later corrections and deletions. It cannot reproduce previously displayed balances after those changes.

## Session scope

Use Spring Security's server-side HTTP sessions in memory for a single application instance. Restarting the server requires users to log in again. Financial data remains in PostgreSQL. Multiple instances would require a shared session store or session affinity.

## Checks for implementation

1. Register two accounts and verify each sees seven protected defaults. Reject a custom category named " salary " while allowing both accounts to create "Freelance".
2. Attempt a cross-account category reference directly in PostgreSQL and verify the foreign key rejects it.
3. Race deletion of a custom category against transaction creation. Verify no dangling reference and no unhandled server error.
4. Reassign an expense to an income category and then delete it. Verify monthly totals, annual totals and all affected goals after each change.
5. Check date boundaries, equal-date ordering, excess decimal precision, negative progress and progress above 100%.
6. Compare summaries with direct ledger aggregation after concurrent inserts, backdated corrections, category moves, last-entry deletion and a forced rollback.
7. Verify goal creation, partial target changes, no-op updates and cascade deletion. Confirm financial writes leave history unchanged.
8. Compare progress against direct ledger totals for mid-month, first-day and future starts across a year boundary.
