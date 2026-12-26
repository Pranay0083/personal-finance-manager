# Personal Finance Manager

A Java 21 and Spring Boot 3.5 API for tracking income, expenses and savings goals. PostgreSQL stores the ledger and monthly category totals. All 17 routes are documented with [request and response examples](docs/05-api-contracts.md).

## Run with Docker Compose

Install Docker with Compose v2 or later. From the repository root, create a local password once. Keep the same password while reusing the database volume.

```sh
if [ ! -e .env ]; then
  (umask 077 && printf 'DB_PASSWORD=%s\n' "$(openssl rand -hex 24)" > .env)
fi
docker compose up --build -d
docker compose logs -f api
```

Once the log shows `Started FinanceApplication`, press Ctrl+C to leave the log viewer. The API listens at `http://127.0.0.1:8080/api`. A request to `GET /api/categories` without a session should return HTTP 401 with a JSON error. Set `API_PORT` in `.env` to change the host port. See [.env.example](.env.example).

Compose binds HTTP only to loopback. The database is available only inside the Compose network. Flyway applies migrations on startup. `docker compose down` stops the services and retains the named database volume.

## Try the API

Run these commands in one shell against a fresh local database. Use a new email if the example account already exists. Use only synthetic data in a demo environment.

```sh
base=http://127.0.0.1:8080/api
jar=$(mktemp)
curl -fsS "$base/auth/register" -H 'Content-Type: application/json' \
  -d '{"username":"alex@example.com","password":"ExamplePass123","fullName":"Alex Patel","phoneNumber":"+1234567890"}'
curl -fsS -c "$jar" "$base/auth/login" -H 'Content-Type: application/json' \
  -d '{"username":"alex@example.com","password":"ExamplePass123"}'
curl -fsS -b "$jar" "$base/categories"
curl -fsS -b "$jar" "$base/transactions" -H 'Content-Type: application/json' \
  -d '{"amount":2500.00,"date":"2024-01-15","category":"Salary","description":"January salary"}'
curl -fsS -b "$jar" "$base/reports/monthly/2024/1"
curl -fsS -b "$jar" -X POST "$base/auth/logout"
rm -f "$jar"
```

For a new account the report shows 2500.00 in Salary, an empty expense map and 2500.00 in net savings. Logging out invalidates the session.

## API guide

All paths below are relative to `/api`. Send JSON for requests with a body. Only registration and login are public. Retain the JSESSIONID cookie for subsequent operations.

| Resource | Operations |
| --- | --- |
| Account | POST `/auth/register`, `/auth/login`, `/auth/logout` |
| Categories | GET and POST `/categories`, DELETE `/categories/{name}` |
| Transactions | GET and POST `/transactions`, PUT and DELETE `/transactions/{id}` |
| Savings goals | GET and POST `/goals`, GET, PUT and DELETE `/goals/{id}` |
| Reports | GET `/reports/monthly/{year}/{month}` and `/reports/yearly/{year}` |

Transaction filters include `startDate`, `endDate`, `categoryId`, `category` and `type`. Date bounds are inclusive. PUT requests update the supplied fields. A transaction's date remains fixed. URL-encode category names when deleting them.

Errors use `code`, `message` and a `fields` map. The [API contracts](docs/05-api-contracts.md) cover validation, status codes, partial updates and compatibility with the assignment test client.

## Run with Java and PostgreSQL

Use JDK 21, PostgreSQL 16 and the included Maven Wrapper. Unix systems need `unzip` for the checksum-pinned Maven ZIP. On Windows use `mvnw.cmd`. Create an empty database and a login with permission to create tables in its schema. Set the connection variables in the shell before startup. Compose's `.env` file is only read by Compose.

```sh
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/finance
export SPRING_DATASOURCE_USERNAME=finance
# Supply SPRING_DATASOURCE_PASSWORD through your shell or secret manager.
./mvnw clean verify
SESSION_COOKIE_SECURE=false java -jar target/personal-finance-manager-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1
```

| Setting | Default or purpose |
| --- | --- |
| SPRING_DATASOURCE_URL | JDBC URL, defaults to jdbc:postgresql://localhost:5432/finance |
| SPRING_DATASOURCE_USERNAME | Defaults to finance |
| SPRING_DATASOURCE_PASSWORD | Required database password |
| PORT | HTTP server port, defaults to 8080 |
| SESSION_COOKIE_SECURE | Defaults to true. Override only for local HTTP. |

## Verify

| Command | Scope |
| --- | --- |
| `./mvnw clean verify` | Unit and MVC tests, executable JAR, JaCoCo 80% line coverage gate |
| `./mvnw -Dtest='*IT' test` | PostgreSQL integration tests including concurrency and rollback |
Use a disposable database for integration tests. They create records and exercise destructive operations on test data. Open `target/site/jacoco/index.html` after a clean verification build.

### Run the assignment tests on Render

Paste this whole block into a macOS or Linux terminal from any directory. It downloads the [assignment script](https://drive.google.com/file/d/1tRFx3e59Wo5W-_oORY4nEvXFvh-DLm7B/view?usp=sharing) into a temporary directory, checks its SHA-256 digest and runs it against the live API. Each run creates two test accounts and sample records on the server. The script and cookie files stay outside the repository.

```sh
(
  set -e
  workdir=$(mktemp -d)
  cd "$workdir"
  curl -fsSL 'https://drive.usercontent.google.com/download?id=1tRFx3e59Wo5W-_oORY4nEvXFvh-DLm7B&export=download&confirm=t' -o financial_manager_tests.sh
  echo '7b69f607a4e2becbc3864288fc1f895698606d2cc0766fcb734e3a9e3b3665f2  financial_manager_tests.sh' | shasum -a 256 -c -
  bash financial_manager_tests.sh https://personal-finance-manager-5eq7.onrender.com/api
)
```

To test locally, replace the URL on the `bash` line with `http://127.0.0.1:8080/api`. The [verification report](docs/07-local-verification.md) explains the fixed dates in the script.

## Design decisions

- Spring Security uses PBKDF2 password hashing and server-side sessions. The principal supplies the account ID. Each registration creates seven protected categories. Composite foreign keys enforce ownership when a transaction references a category.
- Financial amounts use decimal arithmetic. The ledger and its monthly summary update in one transaction. A category move locks affected categories in ID order. Reports read grouped monthly totals, so backdated corrections appear immediately.
- Goals count net income since the start date. For mid-month starts, progress combines the initial partial month's ledger entries with later monthly totals. One query serves the goal list. Goal history records target changes and is removed with the goal.
- Each account uses one implicit currency. Calendar rules use UTC. In-memory sessions require a new login after a restart. This configuration assumes a single application instance.

[Requirements](docs/01-requirements.md) · [Database schema](docs/02-schema.md) · [UML](docs/03-uml.md) · [Data flows](docs/04-data-flow.md) · [Sequence diagrams](docs/06-sequence-diagrams.md)

## Deploy a demo on Render

The [Blueprint](render.yaml) defines a Docker web service and a free PostgreSQL 16 database in Singapore. The [Render profile](src/main/resources/application-render.yml) builds a JDBC URL from private database settings. Credentials come from Render's database references. HTTPS cookies remain secure.

1. Connect the repository to Render and create a [Blueprint](https://render.com/docs/blueprint-spec) from the main branch. Review the service names, region and free plans before applying.
2. Wait for Flyway and the application to start. Check that the service's HTTPS URL followed by `/api/categories` returns 401 without a session.
3. Follow [Run the assignment tests on Render](#run-the-assignment-tests-on-render) with your deployed URL and retain the test summary for submission.

[Render's free tier](https://render.com/docs/free) can suspend idle web services. A cold start may require a fresh login. Free PostgreSQL databases expire after 30 days. Export any data you need before expiry.
