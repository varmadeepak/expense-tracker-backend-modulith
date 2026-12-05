# Expense Tracker

A personal expense tracker built as a Spring Boot **modulith** (see `plan.md`).

## Modules

| Module | Purpose | Phase |
|---|---|---|
| `transaction` | Core ledger: transactions, categories, status, budgets | 1 |
| `insights` | Summaries and totals (reads via `transaction.api` only) | 1 |
| `ingestion` | Capture, parsing and review inbox | 2 |
| `users` | Accounts and authentication | 3 |
| `common` | Shared primitives only: `Money`, `UserId`, `CurrentUser`, `ApiError` | - |

Each module exposes `api/` (public) and keeps `internal/` private. `ModularityTests` enforces this.

## Requirements

- JDK 25
- Docker

## Run

```bash
cd app
./mvnw spring-boot:run     # starts Postgres from compose.yaml automatically
```

- Health: http://localhost:8080/actuator/health
- API docs: http://localhost:8080/swagger-ui.html

## Test

```bash
cd app
./mvnw test                # uses Testcontainers (real Postgres)
```
