# Personal Finance Manager · HTTP API

Stage 5 · Approved · [Requirements](01-requirements.md) · [Schema](02-schema.md) · [Data flows](04-data-flow.md)

All 17 operations use the /api prefix shown below. Examples are independent snapshots. The approved compatibility decisions below reconcile the assignment (pages 6–11) with its [test script](https://drive.google.com/file/d/1tRFx3e59Wo5W-_oORY4nEvXFvh-DLm7B/view?usp=sharing).

## Compatibility decisions

| Topic | Approved contract |
| --- | --- |
| Transaction date | The script expects 2xx even for a date-only PUT. Ignore a supplied date on PUT, apply valid mutable fields and return 200 with the original date. Other immutable fields still reject edits. |
| Category filter | Accept both categoryId from the PDF and category from the script. When both are present, apply both criteria. |
| Category flag | Include the PDF's isCustom and the script's custom with identical values. Include id so clients can filter by categoryId. |

The script assumes December 31, 2026 is a future transaction date and January 1, 2027 is a valid future target. Those checks become stale on their respective dates. Keep the UTC business rules and use dates relative to a controlled clock in project tests. Record any stale fixture failures separately when running the original script.

## Shared rules

- Send JSON bodies with `Content-Type: application/json`. All responses are JSON. GET, DELETE and logout have no request body. Required fields cannot be null or blank. Reject unexpected writable fields, including owner IDs.
- Registration and login are public. Every other operation requires `Cookie: JSESSIONID=<session-id>`. A missing, expired or invalidated session returns 401. Derive ownership from the session.
- IDs are positive integers. An existing transaction or goal belonging to someone else returns 403. A missing one returns 404. Resolve category names within the caller's account only.
- Dates are real calendar dates in YYYY-MM-DD format. Today uses UTC. Amounts are positive JSON numbers with at most 17 integer and two fractional digits. Derived savings and progress may be negative.
- PUT applies a partial update. Omitted fields retain their values. Empty objects return 400. A failed write leaves all related records unchanged.
- Collections return an array under the named key even when empty. Successful creates return 201. Other successes return 200.

### Error response

Example for an invalid transaction amount, HTTP 400. The fields object is empty for errors unrelated to individual fields.

```json
{"code":"VALIDATION_ERROR","message":"Invalid transaction","fields":{"amount":"Must be greater than zero"}}
```

| HTTP | Code | Example |
| --- | --- | --- |
| 400 | VALIDATION_ERROR | Malformed input, invalid range or category in use |
| 401 | UNAUTHORIZED | Invalid login or expired session |
| 403 | FORBIDDEN | Another owner's goal or protected default category |
| 404 | NOT_FOUND | Missing transaction, category or goal |
| 409 | CONFLICT | Duplicate email or category name |

## Authentication

### 01 · POST /api/auth/register

Require a valid email, a password of at least eight characters with a letter and a digit, full name and phone number. Phone format is 7–15 digits with an optional leading plus. Compare trimmed emails case-insensitively. Create the seven default categories atomically with the account.

Request

```json
{"username":"alex@example.com","password":"ExamplePass123","fullName":"Alex Patel","phoneNumber":"+1234567890"}
```

201 · Invalid input returns 400. A duplicate email returns 409.

```json
{"message":"User registered successfully","userId":1}
```

### 02 · POST /api/auth/login

Request

```json
{"username":"alex@example.com","password":"ExamplePass123"}
```

200 · Missing fields return 400. Unknown email and wrong password return the same 401. Example response header over HTTPS is `Set-Cookie: JSESSIONID=<session-id>; Path=/; HttpOnly; Secure; SameSite=Lax`.

```json
{"message":"Login successful"}
```

### 03 · POST /api/auth/logout

Send the session cookie. Invalidate the server session and expire the cookie. Reuse returns 401.

200

```json
{"message":"Logout successful"}
```

## Transactions

### 04 · POST /api/transactions

Require amount, date no later than today and an accessible category name. Description is optional. The category determines type. Invalid input or an unavailable category returns 400.

Request

```json
{"amount":3000.00,"date":"2024-01-15","category":"Salary","description":"January salary"}
```

201

```json
{"id":10,"amount":3000.00,"date":"2024-01-15","category":"Salary","description":"January salary","type":"INCOME"}
```

### 05 · GET /api/transactions

Example request · `GET /api/transactions?startDate=2024-01-01&endDate=2024-01-31&categoryId=1&type=INCOME`

| Optional query field | Meaning |
| --- | --- |
| startDate, endDate | Inclusive bounds, usable independently. Reversed bounds return 400. |
| categoryId | Positive category ID |
| category | Trimmed category name, case-insensitive, e.g. `?category=Salary` |
| type | INCOME or EXPENSE |

Combine filters with AND. Invalid formats return 400. No match returns an empty array. Order by date descending, then ID descending.

200

```json
{"transactions":[{"id":10,"amount":3000.00,"date":"2024-01-15","category":"Salary","description":"January salary","type":"INCOME"}]}
```

### 06 · PUT /api/transactions/{id}

Example request · `PUT /api/transactions/10`. Accept amount, category and description. A null description clears it. Ignore the date field. Reject invalid mutable values with 400. Ownership and existence errors return 403 and 404.

```json
{"amount":3200.00,"date":"2024-01-20","description":"Corrected salary"}
```

200 · The original January 15 date remains.

```json
{"id":10,"amount":3200.00,"date":"2024-01-15","category":"Salary","description":"Corrected salary","type":"INCOME"}
```

### 07 · DELETE /api/transactions/{id}

Example request · `DELETE /api/transactions/10`. Remove the entry and adjust the monthly summary atomically. Subsequent reports and goals exclude it. Errors include 403 and 404.

200

```json
{"message":"Transaction deleted successfully"}
```

## Categories

### 08 · GET /api/categories

Return all defaults and only the caller's custom categories. The example shows a new account.

200

```json
{"categories":[
  {"id":1,"name":"Salary","type":"INCOME","isCustom":false,"custom":false},
  {"id":2,"name":"Food","type":"EXPENSE","isCustom":false,"custom":false},
  {"id":3,"name":"Rent","type":"EXPENSE","isCustom":false,"custom":false},
  {"id":4,"name":"Transportation","type":"EXPENSE","isCustom":false,"custom":false},
  {"id":5,"name":"Entertainment","type":"EXPENSE","isCustom":false,"custom":false},
  {"id":6,"name":"Healthcare","type":"EXPENSE","isCustom":false,"custom":false},
  {"id":7,"name":"Utilities","type":"EXPENSE","isCustom":false,"custom":false}
]}
```

### 09 · POST /api/categories

Require a trimmed nonblank name and type INCOME or EXPENSE. Invalid fields return 400. A name matching an existing category for this user, including defaults, returns 409 regardless of case.

Request

```json
{"name":"Side Business","type":"INCOME"}
```

201

```json
{"id":8,"name":"Side Business","type":"INCOME","isCustom":true,"custom":true}
```

### 10 · DELETE /api/categories/{name}

Example request · `DELETE /api/categories/Side%20Business`. URL-encode the name. A default returns 403, a referenced custom category returns 400 and a name absent from the caller's account returns 404.

200

```json
{"message":"Category deleted successfully"}
```

## Savings goals

Each goal independently counts net income from its start through today, even after its target date. Divide progress by target and multiply by 100, rounding half up to two decimals. Percentages may exceed 100 or be negative. Remaining amount has a floor of zero.

### 11 · POST /api/goals

Require a nonblank goalName, positive targetAmount and future targetDate. Optional startDate defaults to today and must precede targetDate. Invalid input returns 400. Record the initial target in history.

Request

```json
{"goalName":"Emergency Fund","targetAmount":5000.00,"targetDate":"2030-01-01","startDate":"2024-01-01"}
```

201

```json
{"id":20,"goalName":"Emergency Fund","targetAmount":5000.00,"targetDate":"2030-01-01","startDate":"2024-01-01","currentProgress":1000.00,"progressPercentage":20.00,"remainingAmount":4000.00}
```

### 12 · GET /api/goals

Return all owned goals with current progress. No parameters.

200

```json
{"goals":[{"id":20,"goalName":"Emergency Fund","targetAmount":5000.00,"targetDate":"2030-01-01","startDate":"2024-01-01","currentProgress":1000.00,"progressPercentage":20.00,"remainingAmount":4000.00}]}
```

### 13 · GET /api/goals/{id}

Example request · `GET /api/goals/20`. Errors include 400 for invalid ID, 403 and 404.

200

```json
{"id":20,"goalName":"Emergency Fund","targetAmount":5000.00,"targetDate":"2030-01-01","startDate":"2024-01-01","currentProgress":1000.00,"progressPercentage":20.00,"remainingAmount":4000.00}
```

### 14 · PUT /api/goals/{id}

Example request · `PUT /api/goals/20`. Supply targetAmount, targetDate or both. A supplied date must be in the future and after startDate. Reject name and start date changes with 400. Other errors include 403 and 404. Append one history event only when the target changes.

```json
{"targetAmount":6000.00,"targetDate":"2030-02-01"}
```

200

```json
{"id":20,"goalName":"Emergency Fund","targetAmount":6000.00,"targetDate":"2030-02-01","startDate":"2024-01-01","currentProgress":1000.00,"progressPercentage":16.67,"remainingAmount":5000.00}
```

### 15 · DELETE /api/goals/{id}

Example request · `DELETE /api/goals/20`. Delete the goal and its history. Preserve financial transactions. Errors include 403 and 404.

200

```json
{"message":"Goal deleted successfully"}
```

## Reports

Use the caller's monthly summaries. Category names are keys and amounts are positive totals. Net savings equals total income less total expenses. Empty periods return two empty objects and zero net savings. Use a four-digit year from 0001 through 9999. Invalid periods return 400.

### 16 · GET /api/reports/monthly/{year}/{month}

Example request · `GET /api/reports/monthly/2024/1`. Month must be an integer from 1 through 12.

200

```json
{"month":1,"year":2024,"totalIncome":{"Salary":3000.00,"Freelance":500.00},"totalExpenses":{"Food":400.00,"Rent":1200.00,"Transportation":200.00},"netSavings":1700.00}
```

### 17 · GET /api/reports/yearly/{year}

Example request · `GET /api/reports/yearly/2024`. Aggregate the calendar year's monthly totals by category.

200

```json
{"year":2024,"totalIncome":{"Salary":36000.00,"Freelance":6000.00},"totalExpenses":{"Food":4800.00,"Rent":14400.00,"Transportation":2400.00},"netSavings":20400.00}
```
