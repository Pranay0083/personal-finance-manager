# Personal Finance Manager · UML class diagrams

Stage 3 · Proposed Java design for the [requirements](01-requirements.md) and [six-table schema](02-schema.md)

The four views describe the same backend. A repeated class name refers to the same component. Solid lines connect domain objects, diamonds mark lifecycle ownership and dashed arrows show dependencies. Operations show selected responsibilities, with full HTTP contracts reserved for Stage 5.

## 1. Domain model

```mermaid
classDiagram
    direction TB
    class AppUser {
        -Long id
        -String username
        -String passwordHash
        -String fullName
        -String phoneNumber
    }
    class Category {
        -Long id
        -String name
        -CategoryType type
        -boolean custom
    }
    class CategoryType {
        <<enumeration>>
        INCOME
        EXPENSE
    }
    class FinancialTransaction {
        -Long id
        -BigDecimal amount
        -LocalDate transactionDate
        -String description
        +snapshot() LedgerEntry
    }
    class MonthlyCategorySummary {
        -Long id
        -LocalDate monthStart
        -BigDecimal totalAmount
        -long transactionCount
        -Instant updatedAt
    }
    class SavingsGoal {
        -Long id
        -String goalName
        -BigDecimal targetAmount
        -LocalDate startDate
        -LocalDate targetDate
        +target() GoalTarget
    }
    class SavingsGoalHistory {
        -Long id
        -GoalEventType eventType
        -BigDecimal oldTargetAmount
        -BigDecimal newTargetAmount
        -LocalDate oldTargetDate
        -LocalDate newTargetDate
        -Instant createdAt
    }
    class GoalEventType {
        <<enumeration>>
        CREATED
        UPDATED
    }
    AppUser "1" -- "7..*" Category : owns
    AppUser "1" -- "0..*" FinancialTransaction : records
    AppUser "1" -- "0..*" MonthlyCategorySummary : owns
    AppUser "1" -- "0..*" SavingsGoal : sets
    Category ..> CategoryType
    Category "1" -- "0..*" FinancialTransaction : classifies
    Category "1" -- "0..*" MonthlyCategorySummary : groups
    SavingsGoal "1" *-- "1..*" SavingsGoalHistory : retains
    SavingsGoalHistory ..> GoalEventType
```

The six entity classes map to the six approved tables. The enums are stored as text. Associations represent foreign keys. The minimum of seven categories applies after registration commits. The category on a transaction or summary must belong to the same account. A goal owns its history and has no direct relationship to individual transactions.

## 2. Accounts, sessions and categories

```mermaid
classDiagram
    direction TB
    class AuthController {
        +register()
        +login()
        +logout()
    }
    class CategoryController {
        +list()
        +create()
        +delete()
    }
    class RegistrationService {
        +register(RegisterRequest request) RegistrationResponse
    }
    class SessionService {
        +login()
        +logout()
    }
    class CategoryService {
        +seedDefaults()
        +list()
        +create()
        +delete()
    }
    class AccountDetailsService {
        +loadUserByUsername(String username) UserDetails
    }
    class UserRepository {
        +save()
        +findByUsernameIgnoreCase()
    }
    class CategoryRepository {
        +saveAll()
        +listByOwner()
        +findByOwnerAndName()
        +lockByOwnerAndIdsInOrder()
        +deleteCustom()
    }
    AuthController ..> RegistrationService
    AuthController ..> SessionService
    CategoryController ..> CategoryService
    RegistrationService ..> UserRepository
    RegistrationService ..> PasswordEncoder
    RegistrationService ..> CategoryService
    CategoryService ..> CategoryRepository
    SessionService ..> AuthenticationManager
    SessionService ..> SecurityContextRepository
    SessionService ..> SecurityContextLogoutHandler
    DaoAuthenticationProvider ..> AccountDetailsService
    DaoAuthenticationProvider ..> PasswordEncoder
    AccountDetailsService ..> UserRepository
```

Registration saves the password hash and seven defaults in one transaction. Spring Security's AuthenticationManager delegates credential checks to the configured DaoAuthenticationProvider. On login the session service applies session fixation protection and saves the authenticated context. Logout invalidates the session and clears the context.

The security filter chain permits anonymous registration and login only. Protected controllers obtain the account ID from the authenticated principal. Each repository query for private data uses that ID, including queries by category name.

## 3. Ledger writes and reports

```mermaid
classDiagram
    direction TB
    class TransactionController {
        +create()
        +list()
        +update()
        +delete()
    }
    class ReportController {
        +monthly()
        +yearly()
    }
    class TransactionService {
        +create()
        +list()
        +update()
        +delete()
    }
    class LedgerEntry {
        <<record>>
        Long userId
        Long categoryId
        LocalDate transactionDate
        BigDecimal amount
    }
    class SummaryUpdater {
        +add(LedgerEntry entry)
        +change(LedgerEntry before, LedgerEntry after)
        +remove(LedgerEntry entry)
    }
    class TransactionRepository {
        +searchByOwner()
        +lockByOwnerAndId()
        +save()
        +delete()
    }
    class SummaryRepository {
        +incrementOrInsert()
        +adjustAmount()
        +decrementOrDelete()
        +totalsByCategory()
    }
    class ReportService {
        +monthly()
        +yearly()
    }
    TransactionController ..> TransactionService
    TransactionService ..> TransactionRepository
    TransactionService ..> CategoryRepository
    TransactionService ..> SummaryUpdater
    FinancialTransaction ..> LedgerEntry
    SummaryUpdater ..> LedgerEntry
    SummaryUpdater ..> SummaryRepository
    ReportController ..> ReportService
    ReportService ..> SummaryRepository
```

TransactionService owns the write transaction. It locks an existing entry before changing it, captures immutable values before mutation and locks affected categories in ascending ID order. SummaryUpdater joins that transaction and uses the entry date to select the month. If either write fails, both roll back.

| Change | SummaryUpdater responsibility |
| --- | --- |
| New transaction | Add the amount and one entry, creating the row if needed. |
| Amount edit | Apply the difference without changing the count. |
| Category change | Remove the old entry and add the new entry, including any amount change. |
| Description edit | Skip the summary write. |
| Deletion | Remove the entry and delete a summary when its last entry disappears. |

ReportService uses the same grouped query for both periods. It supplies an inclusive first month and exclusive end month, then calculates net savings from income and expense totals. Reports require no ledger scan.

## 4. Savings goals, history and progress

```mermaid
classDiagram
    direction TB
    class GoalController {
        +create()
        +list()
        +get()
        +update()
        +delete()
    }
    class GoalService {
        +create()
        +list()
        +get()
        +update()
        +delete()
    }
    class GoalRepository {
        +save()
        +lockByOwnerAndId()
        +delete()
    }
    class GoalTarget {
        <<record>>
        BigDecimal amount
        LocalDate date
    }
    class GoalHistoryRepository {
        +append(SavingsGoalHistory event)
    }
    class GoalProgressRepository {
        +findOneWithNetSavings()
        +listWithNetSavings()
    }
    class GoalProgressCalculator {
        +calculate(GoalTarget target, BigDecimal netSavings) GoalProgress
    }
    class GoalProgress {
        <<record>>
        BigDecimal currentProgress
        BigDecimal progressPercentage
        BigDecimal remainingAmount
    }
    GoalController ..> GoalService
    GoalService ..> GoalRepository
    GoalService ..> GoalHistoryRepository
    GoalService ..> GoalProgressRepository
    GoalService ..> GoalProgressCalculator
    SavingsGoal ..> GoalTarget
    GoalProgressCalculator ..> GoalTarget
    GoalProgressCalculator ..> GoalProgress
    GoalProgressRepository ..> FinancialTransaction : partial month
    GoalProgressRepository ..> MonthlyCategorySummary : whole months
    GoalProgressRepository ..> SavingsGoal : start date
```

GoalService writes a CREATED event with each new goal. An update locks the goal, compares the previous and proposed GoalTarget values and appends one UPDATED event only if a value changes. Goal and history writes commit together. Deleting the goal cascades to its history.

GoalProgressRepository uses one SQL statement for a list of goals. It aggregates the initial partial month and subsequent monthly summaries separately before combining them to avoid double counting. A first-day start uses summaries alone. A future start or empty period returns zero. GoalProgressCalculator applies the approved percentage and remaining amount rules.

For a March 15 start, a March 14 expense is excluded, a March 15 expense counts through the ledger and April activity counts through summaries. A later correction changes progress without producing a target history event.

## Shared conventions

- Controllers validate request DTOs and return response DTOs. Entities and password hashes stay internal. Java records in these views are immutable values with no additional tables.
- Services use an injected UTC Clock for date rules. Repository interfaces use Spring Data JPA with custom PostgreSQL queries for locking, atomic aggregate updates and batched goal reads.
- A GlobalExceptionHandler maps validation, ownership, missing resource and conflict errors. Spring Security handles unauthenticated and forbidden requests that fail before reaching a controller. Both paths use a common error response.
- The five controllers cover 17 operations. Summary updates and goal history remain internal.
