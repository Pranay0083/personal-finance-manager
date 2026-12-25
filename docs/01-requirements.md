# Personal Finance Manager backend

Stage 1 · Approved requirements

The backend exposes 17 operations under `/api`. The assignment defines functionality on pages 1–3, engineering and delivery requirements on pages 3–6, and the API contract on pages 6–11. Approved decisions below cover details the assignment leaves open.

## Functional requirements

| ID | Area | Required behavior |
| --- | --- | --- |
| FR-01 | Registration | Require a valid email as username, secure password, full name and valid phone number. Reject duplicate usernames. Return the new user ID. |
| FR-02 | Login and logout | Authenticate by email and password. Issue a secure session cookie. Only registration and login are public. Invalidate the session on logout and reject reuse. |
| FR-03 | Ownership | Restrict all reads, writes, filters and calculations to the authenticated account. Shared default categories are read-only. |
| FR-04 | Categories | Provide Salary as income and Food, Rent, Transportation, Entertainment, Healthcare and Utilities as expenses. List defaults and the user's custom categories with type and custom flag. |
| FR-05 | Custom categories | Allow creation by name and type (INCOME or EXPENSE). Enforce unique names per user. Allow deletion by name only for owned custom categories without transaction references. |
| FR-06 | Record transactions | Require a positive decimal amount, a real YYYY-MM-DD date no later than today and an accessible, active category by name. Accept an optional description. Derive income or expense from the category. |
| FR-07 | Find transactions | List newest first. Support date range, category ID and transaction type filters, individually and together. |
| FR-08 | Change transactions | Allow changes to amount, category and description. Keep the date immutable. Apply changes to reports and goal progress. Exclude deleted entries from lists and all calculations. |
| FR-09 | Manage goals | Require a name, positive target amount and future target date. Default the optional start date to the creation date. Support list, individual retrieval, changes to target amount or target date, and deletion. |
| FR-10 | Track progress | For each goal independently, subtract expenses from income since its start date. Return current progress, percentage of target and remaining amount. Overlapping goals can count the same transactions. |
| FR-11 | Monthly report | For a given year and month, group income and expenses separately by category and return net savings across categories. |
| FR-12 | Yearly report | Aggregate all months in the requested year into the same category totals and net savings. |

## Non-functional requirements and technical constraints

| ID | Requirement | Verification |
| --- | --- | --- |
| NFR-01 | Use Java 17+ or Kotlin, Spring Boot 3.x, Spring Security and Maven or Gradle. H2 is optional. | Build and test from a clean checkout. |
| NFR-02 | Enforce secure cookie sessions and data isolation. | Test unauthenticated access, session expiry, logout and cross-account reads and writes. Inspect cookie flags in the deployed environment. |
| NFR-03 | Validate all inputs. Return descriptive errors and avoid 5xx responses for known scenarios. | Test 200 for successful reads, updates, deletes, login and logout, 201 for creation, 400 for invalid input, 401 for invalid credentials or sessions, 403 for forbidden access, 404 for missing records and 409 for duplicates. |
| NFR-04 | Separate controllers, services and repositories. Use request and response DTOs distinct from entities, global exception handling with @ControllerAdvice and external configuration. | Review dependency boundaries, error handling and configuration files. |
| NFR-05 | Use JUnit 5 and Mockito, mock external dependencies appropriately and achieve at least 80% unit test coverage. | Generate a coverage report and enforce the threshold during the build. |
| NFR-06 | Provide README setup and usage instructions, API documentation, design decisions and JavaDoc on public classes and methods. | Follow the README from a clean checkout and review the public API documentation. |

## Approved decisions

- Use Java 21, Maven and PostgreSQL. Measure unit test line coverage with JaCoCo.
- Use decimal arithmetic with two fractional digits for money, one currency per account and no conversion. Reject excess monetary precision. Round percentages to two places, half up.
- Use UTC for today and inclusive date boundaries. Break transaction date ties by descending ID. An empty period returns empty category maps and zero savings.
- Return category IDs and identical isCustom and custom flags. Accept categoryId and category name filters together or separately. Support the type filter required in the prose. Trim category names and compare case-insensitively, reserving default names. Different users may reuse custom names.
- Accept partial updates as shown in the examples. Ignore a supplied transaction date on PUT and return 200 for an otherwise valid request, including a date-only update. Reject changes to other immutable fields. Reject deletion of an in-use category with 400 and of a default with 403.
- Require a goal start date before its target date. Count transactions from the start through today, including after the target date. Show actual net progress even when negative or above target. Calculate percentage as 100 × progress / target and remaining amount as max(target − progress, 0).
- Require at least eight password characters including a letter and a digit, store only adaptive password hashes and use HttpOnly, SameSite cookies with Secure over HTTPS. Review validation rules against the supplied test script before implementation.

## Acceptance examples

1. Two users create a category named Freelance. Each sees only their own entries. Neither can edit the other's transactions or retrieve the other's goals.
2. A goal starts on March 1 with a target of 1,000. February income does not count. March income of 800 and expenses of 200 produce progress of 600, completion of 60% and 400 remaining. Deleting the expense changes both March and annual savings by 200 and raises progress to 800.
3. A category in use cannot be deleted. Once its last transaction is deleted or reassigned, its owner can delete it. Subsequent transactions using the deleted name fail validation.

## Delivery checklist from the assignment

The assignment calls for a public GitHub repository with source, tests and documentation, a live API on Render or similar hosting, and a run of the [provided test script](https://drive.google.com/file/d/1tRFx3e59Wo5W-_oORY4nEvXFvh-DLm7B/view?usp=sharing) against the deployment. The 86 passing tests shown in the PDF are an example. Record actual results and capture a screenshot for submission with the repository and deployment links. The stated deadline is one week from assignment date.

Publication, deployment and email submission are separate from this requirements review.
