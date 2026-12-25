# Personal Finance Manager · Sequence diagrams

Stage 6 · Approved · [API contracts](05-api-contracts.md) · [UML](03-uml.md) · [Schema](02-schema.md)

The operation numbers match the API contracts. Read each diagram from top to bottom. Dashed arrows carry results. The API participant includes the controller and error handling. Database calls pass through the repositories in the UML.

Every protected request passes through the session check in diagram 2. Later diagrams start with the authenticated owner. Invalid inputs return 400 before any mutation. For transaction and goal IDs, ownership failures return 403 and missing records return 404. Failed writes roll back before an error reaches the client.

## 1. Register an account

**01** · POST /api/auth/register

```mermaid
sequenceDiagram
    actor C as Client
    participant A as API
    participant R as RegistrationService
    participant K as CategoryService
    participant D as PostgreSQL
    C->>A: Email, password, full name and phone
    A->>R: Validated registration
    R->>R: Normalize email and hash password
    R->>D: Begin and insert account
    alt Duplicate email
        R->>D: Roll back
        R-->>A: Conflict
        A-->>C: 409
    else Account inserted
        D-->>R: User ID
        R->>K: Seed defaults for this user
        K->>D: Insert seven categories in the same transaction
        K-->>R: Defaults created
        R->>D: Commit
        R-->>A: User ID
        A-->>C: 201 Registration confirmation
    end
```

A failed category insert also removes the pending account. Registration does not establish a session.

## 2. Login, protected requests and logout

**02** · POST /api/auth/login<br>
**03** · POST /api/auth/logout

```mermaid
sequenceDiagram
    actor C as Client
    participant A as API
    participant S as Spring Security and SessionService
    participant U as UserRepository
    participant H as Session store
    C->>A: Login credentials
    A->>S: Authenticate
    S->>U: Look up normalized email
    U-->>S: Account and password hash or absent
    S->>S: Verify credentials
    alt Invalid credentials
        S-->>A: Authentication failed
        A-->>C: 401
    else Valid credentials
        S->>H: Create or rotate session and save identity
        H-->>S: Session ID
        S-->>A: Authenticated
        A-->>C: 200 and session cookie
    end
    C->>S: Protected request with optional cookie
    S->>H: Resolve session
    H-->>S: Owner or absent
    alt Missing, expired or invalidated
        S-->>C: 401
    else Authenticated logout
        S->>H: Invalidate session
        S->>S: Clear security context
        S-->>C: 200 and expired cookie
    else Other authenticated request
        S->>A: Request and trusted owner ID
        A-->>C: Operation result
    end
```

## 3. Create, update or delete a transaction

**04** · POST /api/transactions<br>
**06** · PUT /api/transactions/{id}<br>
**07** · DELETE /api/transactions/{id}

```mermaid
sequenceDiagram
    participant A as API
    participant T as TransactionService
    participant M as SummaryUpdater
    participant D as PostgreSQL
    A->>T: Owner and requested change
    T->>D: Begin
    opt Update or delete
        T->>D: Lock owned transaction by ID
        D-->>T: Previous entry
        T->>T: Capture old amount, date and category
    end
    T->>T: Ignore date on PUT and validate mutable values
    alt Date-only PUT
        T->>D: Commit without writing
        T-->>A: 200 Original entry
    else Create, mutable edit or delete
        T->>D: Resolve and lock owned categories in ID order
        D-->>T: Category IDs and types
        T->>D: Insert, update or delete ledger entry
        opt Amount, category or entry count changed
            T->>M: Previous and new entry values
            M->>D: Apply monthly deltas in same transaction
            D-->>M: Result
            M-->>T: Success or failure
        end
        alt Summary write failed
            T->>D: Roll back ledger and summary changes
            T-->>A: Propagate failure
        else All required writes succeeded
            T->>D: Commit
            T-->>A: 201 Created or 200 Updated or deleted
        end
    end
```

A creation adds one contribution. A deletion removes one and drops an empty summary row. Reassignment removes the old contribution and adds the new one. An amount edit changes the total by the difference. A description edit writes only to the ledger. No financial write appends goal history.

## 4. Filter transactions

**05** · GET /api/transactions

```mermaid
sequenceDiagram
    participant A as API
    participant T as TransactionService
    participant R as TransactionRepository
    A->>T: Owner, dates, categoryId, category and type
    T->>T: Check inclusive bounds and filter formats
    alt Invalid range or filter
        T-->>A: 400
    else Valid filters
        T->>R: Combine owner and all supplied filters with AND
        R-->>T: Entries with category and type, newest first
        T-->>A: 200 Transactions array, possibly empty
    end
```

## 5. List, create or delete categories

**08** · GET /api/categories<br>
**09** · POST /api/categories<br>
**10** · DELETE /api/categories/{name}

```mermaid
sequenceDiagram
    participant A as API
    participant K as CategoryService
    participant D as PostgreSQL
    A->>K: Owner and category operation
    alt List
        K->>D: Read defaults and custom categories for owner
        D-->>K: Owned categories
        K-->>A: 200 List with id, isCustom and custom
    else Create
        K->>D: Insert trimmed name and type as custom
        alt Name conflicts within account
            D-->>K: Unique constraint violation
            K-->>A: 409
        else Insert committed
            D-->>K: New category
            K-->>A: 201 Category with both flags
        end
    else Delete
        K->>D: Begin and lock category by owner and name
        D-->>K: Category or absent
        alt Missing or protected default
            K->>D: Roll back
            K-->>A: 404 Missing or 403 Protected
        else Custom category
            K->>D: Delete under foreign key constraints
            alt Still referenced
                K->>D: Roll back
                K-->>A: 400 Category in use
            else Unreferenced
                K->>D: Commit
                K-->>A: 200 Deleted
            end
        end
    end
```

## 6. Maintain goals and target history

**11** · POST /api/goals<br>
**14** · PUT /api/goals/{id}<br>
**15** · DELETE /api/goals/{id}

```mermaid
sequenceDiagram
    participant A as API
    participant G as GoalService
    participant D as PostgreSQL
    A->>G: Owner and goal change
    G->>D: Begin
    opt Update or delete
        G->>D: Lock owned goal
        D-->>G: Current goal and previous target
    end
    alt Delete
        G->>D: Delete goal and cascade to history
        G->>D: Commit
        G-->>A: 200 Deleted
    else Create or update
        G->>G: Validate target and start date
        alt New goal
            G->>D: Insert goal and CREATED history event
        else Target amount or date changed
            G->>D: Update goal and append UPDATED with old and new targets
        else Unchanged target
            Note over G,D: No writes
        end
        G->>G: Load progress using diagram 7 in this transaction
        G->>D: Commit
        G-->>A: 201 Created or 200 Updated with progress
    end
```

The target and history event commit together. Deleting a goal preserves its financial transactions.

## 7. Retrieve one goal or a list with progress

**12** · GET /api/goals<br>
**13** · GET /api/goals/{id}

```mermaid
sequenceDiagram
    participant A as API
    participant G as GoalService
    participant R as GoalProgressRepository
    participant D as PostgreSQL
    participant P as GoalProgressCalculator
    A->>G: Owner and optional goal ID
    G->>R: Request goals and net savings through today UTC
    R->>D: One batched query for all selected goals
    Note over D: Sum initial partial months from ledger entries
    Note over D: Sum remaining months from category summaries
    Note over D: Combine disjoint totals and preserve inactive goals
    D-->>R: One row per goal with net savings
    R-->>G: Goal projections
    loop Each returned goal, no further database queries
        G->>P: Target and net savings
        P-->>G: Progress, percentage and remaining amount
    end
    G-->>A: 200 Single goal or goals array
```

A March 15 start uses March 15–31 ledger entries and summaries from April onward. A March 1 start uses summaries from March onward. Both calculations stop at today. A future start yields zero. Only the calculation loops over the results.

## 8. Generate monthly and yearly reports

**16** · GET /api/reports/monthly/{year}/{month}<br>
**17** · GET /api/reports/yearly/{year}

```mermaid
sequenceDiagram
    participant A as API
    participant R as ReportService
    participant S as SummaryRepository
    participant D as PostgreSQL
    A->>R: Owner and requested period
    R->>R: Validate year and optional month
    alt Invalid period
        R-->>A: 400
    else Valid period
        R->>S: Owner, inclusive start and exclusive end
        S->>D: Group monthly summaries by category and type
        D-->>S: Totals with category names
        S-->>R: Grouped rows or empty result
        R->>R: Separate income and expenses and compute net savings
        R-->>A: 200 Period, category maps and net savings
    end
```

An empty period returns empty maps and zero savings. Neither report scans the transaction ledger or writes a report record.
