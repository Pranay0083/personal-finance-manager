# Personal Finance Manager · Data flow diagrams

Stage 4 · Approved · [Requirements](01-requirements.md) · [Schema](02-schema.md) · [UML](03-uml.md)

Rectangles represent external clients, rounded nodes represent processes and cylinders represent data stores. Each arrow names the data that moves. D1–D6 are PostgreSQL tables. S is the server's in-memory session store. Repeated identifiers refer to the same process or store across views.

## Level 0 · System boundary

```mermaid
flowchart LR
    C["User's client"]
    P(["0 · Finance backend"])
    C -->|Registration details or credentials| P
    C -->|Session cookie and operation inputs| P
    P -->|Account confirmation or session cookie| C
    P -->|Categories, transactions, goals or reports| C
    P -->|Change confirmations or errors| C
```

Only registration and login are public. A protected operation receives its account ID from the validated session. Clients cannot select an owner by supplying an ID in the request.

## Level 1 · Authenticated operations

```mermaid
flowchart TB
    C["User's client"]
    A(["1 · Manage accounts and validate sessions"])
    S[("S · Sessions")]
    B(["2 · Manage categories"])
    T(["3 · Manage transactions"])
    G(["4 · Manage goals"])
    R(["5 · Generate reports"])
    C -->|Credentials, registration or session request| A
    A -->|New session or invalidation| S
    S -->|Session identity and expiry| A
    A -->|Account result, cookie or access error| C
    A -->|Owner and category request| B
    A -->|Owner and transaction request| T
    A -->|Owner and goal request| G
    A -->|Owner and report period| R
    B -->|Categories or change result| C
    T -->|Transactions or change result| C
    G -->|Goals with progress or deletion result| C
    R -->|Category totals and net savings| C
```

Process 1 includes the Spring Security filter chain. Missing or expired sessions stop there. Each downstream process also checks ownership and validates its inputs. Its result can be an error. The following diagrams expand the database flows.

## Level 2 · Accounts and categories

```mermaid
flowchart LR
    C["User's client"]
    A(["1.1 · Register account"])
    L(["1.2 · Authenticate"])
    U[("D1 · app_user")]
    K[("D2 · category")]
    S[("S · Sessions")]
    B(["2 · Manage categories"])
    T[("D3 · financial_transaction")]
    C -->|Profile and password| A
    A -->|Profile and password hash| U
    A -->|Owner and seven default categories| K
    A -->|Registration result| C
    C -->|Email and password| L
    U -->|Account ID and stored hash| L
    L -->|Authenticated identity| S
    L -->|Session cookie or login error| C
    K -->|Owned category names, types and flags| B
    T -->|Reference existence for deletion| B
    B -->|Custom category or permitted deletion| K
```

Registration commits the account and defaults together. Logout invalidates the session in S. A category deletion requires ownership, a custom category and no remaining transactions. Foreign keys protect against concurrent references.

## Level 2 · Ledger and reports

```mermaid
flowchart TB
    A(["1 · Session validation"])
    W(["3.1 · Apply transaction change"])
    Q(["3.2 · Filter transactions"])
    M(["3.3 · Adjust monthly totals"])
    R(["5 · Generate report"])
    K[("D2 · category")]
    T[("D3 · financial_transaction")]
    D[("D4 · monthly_category_summary")]
    C["User's client"]
    A -->|Owner and requested change| W
    A -->|Owner and filters| Q
    A -->|Owner and month or year| R
    K -->|Owned category and type| W
    T -->|Locked previous entry for edit or deletion| W
    W -->|New, changed or deleted entry| T
    W -->|Previous and new financial values| M
    M -->|Amount and count adjustments| D
    W -->|Committed change result| C
    T -->|Matching owned entries| Q
    K -->|Category name and type| Q
    Q -->|Newest first transactions| C
    D -->|Monthly totals in requested period| R
    K -->|Category names and types| R
    R -->|Income, expenses and net savings| C
```

Processes 3.1 and 3.3 share one database transaction. If either write fails, neither change persists. The transaction date determines the affected month, including for backdated entries. Reports read the summaries and categories. They never need to scan D3.

| Financial change | Effect on D4 |
| --- | --- |
| Create | Add the amount and increment the count. Create the row if needed. |
| Correct the amount | Apply the difference and keep the count. |
| Reassign the category | Remove the previous contribution and add the new one. |
| Edit only the description | Skip the summary write. |
| Delete | Remove the contribution. Delete the row when its last entry disappears. |

## Level 2 · Goal changes and progress

```mermaid
flowchart TB
    A(["1 · Session validation"])
    W(["4.1 · Maintain goal and history"])
    P(["4.2 · Calculate progress"])
    G[("D5 · savings_goal")]
    H[("D6 · savings_goal_history")]
    T[("D3 · financial_transaction")]
    D[("D4 · monthly_category_summary")]
    K[("D2 · category")]
    C["User's client"]
    A -->|Owner and goal change| W
    A -->|Owner and goal selection| P
    G -->|Locked previous target| W
    W -->|New goal, revised target or deletion| G
    W -->|Creation, target change or cascading deletion| H
    W -->|Owner and saved goal ID| P
    W -->|Deletion result| C
    G -->|Start date and current target| P
    T -->|Entries in partial starting month| P
    D -->|Totals for subsequent months or full starting month| P
    K -->|Income or expense classification| P
    P -->|Goals, net progress, percentage and remaining amount| C
```

Goal creation and actual target changes update D5 and D6 atomically. A no-op update produces no history event. Deleting the parent goal cascades to its history. Financial changes affect progress through D3 and D4 without adding target history records.

For a mid-month start, use individual entries from the start date through the end of that month and summaries from the next month onward. For a first-day start, use summaries throughout. Both sources share one query snapshot, exclude future activity and cover disjoint dates. Goal lists use one batched query.

### Worked example

A goal starts March 15. A user corrects a March 20 Food expense from 80 to 50. With all other entries unchanged, March Food expenses fall by 30 and both monthly and yearly net savings rise by 30. The goal gains 30 through D3. A goal starting March 1 gains the same 30 through D4. A goal starting March 21 is unaffected. No goal receives the correction twice, and D6 stays unchanged.
