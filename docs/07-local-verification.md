# Local verification · Step 7.9

The packaged Java 21 application ran on loopback with disposable PostgreSQL 16 databases. No public deployment was involved.

| Check | Passed | Failed | Skipped |
| --- | ---: | ---: | ---: |
| JUnit unit and Spring MVC tests | 86 | 0 | 0 |
| PostgreSQL integration tests | 29 | 0 | 0 |

JaCoCo measured 465 of 501 executable lines (92.81%) in the clean unit and MVC build. The 80% minimum remains in place. The integration run was separate.

## Assignment script

The [supplied script](https://drive.google.com/file/d/1tRFx3e59Wo5W-_oORY4nEvXFvh-DLm7B/view?usp=sharing) compares some JSON number tokens as text. The first run passed 76 of 86 checks. The ten mismatches concerned trailing zeros. The API now emits zero current progress and net savings as `0`, and percentages with one or two decimal places. Calculations retain decimal precision. The script ran unchanged against the rebuilt JAR.

```text
Base URL: http://127.0.0.1:60459/api
Total Tests Executed: 86
Tests Passed: 86
Tests Failed: 0
Success Rate: 100%
```

The port above was temporary. The script uses fixed dates for a future transaction (2026-12-31) and a future savings target (2027-01-01). Those expectations expire on the respective dates in UTC.

## Reproduce locally

1. Run `./mvnw clean verify` with Java 21. Open `target/site/jacoco/index.html` for the unit and MVC coverage report.
2. Set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` for a disposable PostgreSQL database. Integration tests create records and apply migrations. Run `./mvnw -Dtest='*IT' test`.
3. With a fresh test database, run `SESSION_COOKIE_SECURE=false java -jar target/personal-finance-manager-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1 --server.port=8080`. This cookie override is for local HTTP only. Keep secure cookies enabled on HTTPS.
4. In a separate temporary directory containing the downloaded script, run `bash financial_manager_tests.sh http://127.0.0.1:8080/api`. The script writes and removes session cookie files in that directory.
