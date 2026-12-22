# Expense Capture: Modulith Build Plan (Ledger First)

## 1. Goal

Build a low-friction personal expense app as a **modular monolith (modulith)**, then later extract services (Go capture first) and document the migration with evidence.

**Order of work:** ledger first, then capture and parser, then auth, then extraction.

**Principles**
- I write the code. Claude is used for plans, hints when stuck, and reviews.
- Boundaries are enforced from the first commit, not cleaned up later.
- Every milestone has a "done when" test. No milestone is finished without it.
- Money is never a float or a string.
- Keep notes: one short ADR per significant decision.

---

## 2. Tech stack

| Concern | Choice |
|---|---|
| Language / framework | Java 21, Spring Boot 3.x |
| Build | Maven or Gradle (pick one, don't switch) |
| Database | PostgreSQL |
| Schema management | `schema.sql` is the source of truth (runs on startup, `IF NOT EXISTS`); Hibernate `ddl-auto=validate` (checks entities match the tables) |
| Module enforcement | Spring Modulith and/or ArchUnit |
| Testing | JUnit 5, Testcontainers (real Postgres), MockMvc / RestAssured |
| API docs | springdoc-openapi |
| Local setup | Docker Compose (Postgres first, Kafka and Redis later) |
| Observability (later) | Micrometer, Prometheus, Grafana, structured logs |

---

## 3. Repository layout

```
expense-app/
  README.md
  plan.md
  docs/
    adr/                 # one short decision record per decision
    api/                 # OpenAPI notes, event contracts
  docker-compose.yml
  app/                   # the single Spring Boot application
    src/main/java/com/yourname/expense/
      ledger/            # CORE: transactions, categories, budgets rules
      capture/           # candidates, review inbox (Phase 2)
      parser/            # rule-based parsing (Phase 2)
      reporting/         # read models and summaries
      auth/              # added after ledger (Phase 3)
      shared/            # tiny: error model, money type, ids. Keep it small.
    src/test/java/...
```

### Module rules (enforced by tests)

1. Each module has a **public API package** (interfaces and DTOs) and **internal packages** nobody else may import.
2. **No cross-module database joins or foreign keys.** Reference other modules by ID only.
3. **No shared entity classes** between modules. Pass DTOs or IDs.
4. Modules talk through public service interfaces or application events.
5. `shared/` holds only primitives (money, error format, id types). If it grows business logic, something is wrong.
6. Each module owns its own tables. All tables use plain names in the `public` schema (e.g. `transactions`), grouped by owning module in `schema.sql`. Only the owning module touches them.

---

## 4. Handling identity before auth exists

Auth comes later, but **ownership rules start now**. Otherwise they get bolted on and missed.

- Create a `CurrentUser` interface in `shared` (or a small `identity` API) with one method: `UserId currentUserId()`.
- Every ledger service method takes the user ID from that interface, never from a request body, URL or header chosen by the client.
- Temporary implementation, **dev profile only**: returns a configured fixed user, or a user chosen by a dev-only header. It must not exist in non-dev profiles (the app should fail to start without a real implementation).
- Every repository query filters by `userId`.
- Write the **isolation test now** using two fake users. When auth arrives, only the `CurrentUser` implementation changes.

This is the seam that makes adding auth later painless, and it's something to explain in interviews.

---

## 5. Domain design (ledger)

### Transaction

| Field | Notes |
|---|---|
| `id` | UUID |
| `userId` | owner, from `CurrentUser` |
| `amount` | `NUMERIC(19,4)`, `BigDecimal` in Java. Always positive; direction is separate if needed |
| `currency` | ISO code, e.g. INR |
| `occurredAt` | timestamp with timezone |
| `merchant` | normalized, nullable |
| `paymentMethod` | enum: CARD, UPI, CASH, TRANSFER, UNKNOWN |
| `captureSource` | enum: MANUAL, ANDROID_NOTIFICATION, SHARED_TEXT, SHARED_IMAGE, CSV (only MANUAL for now) |
| `sourceReference` | provider transaction id, nullable |
| `idempotencyKey` | unique per user |
| `status` | PENDING, CONFIRMED, REVERSED, IGNORED |
| `categoryId` | nullable |
| `createdAt`, `updatedAt` | audit |

**Keep `paymentMethod` and `captureSource` as separate columns.** They answer different questions.

### Category
`id`, `userId`, `name`, `parentId` (optional), unique on (`userId`, `name`).

### Budget (later in Phase 1)
`id`, `userId`, `categoryId` (nullable for overall), `period` (monthly), `limitAmount`, `currency`.

### Status rules (write them as a small state machine)

```
PENDING   -> CONFIRMED | IGNORED | REVERSED
CONFIRMED -> REVERSED  | IGNORED
REVERSED  -> (terminal)
IGNORED   -> CONFIRMED (user un-ignores)
```
Reject any other transition with a clear error.

---

## 6. Milestones

Each milestone ends with something runnable and a test that proves it.

### M0: Project skeleton (1 weekend)
- Repo, Spring Boot app, Postgres in Docker Compose
- Module packages created (empty), Spring Modulith / ArchUnit test that **fails if a boundary is broken**
- README with one-command local run
- Health endpoint, consistent error response format
- **Done when:** `docker compose up` + app start works, and a deliberate bad import makes the boundary test fail.

### M1: Transaction CRUD with correct money and ownership
- Create, get, list, update, delete (or soft delete) transactions
- `BigDecimal` amounts, currency validation, timezone-safe timestamps
- Validation errors return useful messages (field + reason)
- `CurrentUser` seam with the dev-only implementation
- Pagination and date-range filter on list
- **Done when:**
  - amounts round-trip exactly (e.g. 0.1 + 0.2 style tests)
  - a test proves user A cannot read, update or delete user B's transactions
  - invalid input is rejected with clear errors

### M2: Idempotent create
- `Idempotency-Key` header (or field) required on create
- Same key + same payload returns the original result, no new row
- Same key + different payload returns a conflict error
- Unique constraint on (`userId`, `idempotencyKey`) enforced by the database, not only in code
- **Done when:** a concurrent test sends the same request 20 times in parallel and exactly one row exists.

### M3: Categories and status state machine
- Category CRUD, assign categories to transactions
- Status transitions enforced as above
- **Done when:** every legal transition passes, every illegal one is rejected, with tests for each.

### M4: Reporting basics
- Monthly summary, totals by category, totals by date range
- Reporting reads through the ledger's public API (no direct table access into ledger internals)
- Correct handling of reversed and ignored transactions (excluded or netted, as decided in an ADR)
- **Done when:** report totals match hand-calculated expectations from a fixed test dataset.

### M5: Budgets (optional but good)
- Monthly budget per category, with a "spent vs limit" query
- **Done when:** edge cases (month boundaries, timezone, reversed transactions) are covered by tests.

**Phase 1 checkpoint:** a trustworthy manual-entry ledger. Tag it in git, write the README, and record a short ADR list.

### Phase 2: Capture and parsing (modules in the same app)

- **M6:** `capture` module: `capture_candidate` table, submit endpoint, review inbox (list, edit, confirm, ignore). Confirming a candidate creates a ledger transaction through the ledger's public API, exactly once.
- **M7:** `parser` module: rule-based parsing for 2 or 3 alert formats behind a `Parser` interface. Build a **test corpus of sample messages first**. Uncertain results go to review, never guessed.
- **M8:** Dedup fingerprint and pending / settled / reversed reconciliation.
- **Done when:** the corpus passes, the same payment arriving twice yields one transaction, and a pending → settled → refunded sequence ends in a correct single record.

### Phase 3: Auth module
- Email/password (Argon2id or BCrypt), Google sign-in, JWT access tokens, rotating refresh tokens, email verification, password reset, login rate limiting
- Replace the dev `CurrentUser` with the token-based one. Delete the dev implementation.
- **Done when:** the isolation test still passes unchanged, plus tests for token tampering, expiry, refresh reuse, and account enumeration responses.

### Phase 4: Prepare for extraction
- Replace direct calls between capture and ledger with internal events or interfaces that look like APIs
- Confirm no cross-module joins remain
- Add metrics: parse success rate, duplicate rate, review rate, p99 latency
- Baseline load test numbers (save them for the before/after comparison)

### Phase 5: Extract (strangler style)
- Go capture service first (rate limiting, idempotency check, graceful shutdown, Kafka producer)
- Outbox in the ledger, idempotent consumers, dead-letter path
- Route a slice of traffic to the new service, keep the monolith path for rollback
- Before/after numbers and an ADR for each extraction
- Extract others (auth, etc.) only if you can state the reason in one sentence.

---

## 7. Testing approach

- Use **Testcontainers** with real Postgres. Don't mock the database for repository or constraint tests.
- Keep a permanent **isolation test** (user A vs user B) that runs in CI.
- Keep a **boundary test** that fails on illegal module imports.
- Test money with awkward decimals and currency edge cases.
- Test concurrency for idempotency with real parallel requests.

---

## 8. Definition of done (every milestone)

- [ ] Code merged with tests passing
- [ ] `schema.sql` updated for any table change (NOT NULL, CHECK, UNIQUE, indexes), and entity matches it
- [ ] No raw sensitive data in logs
- [ ] Boundary and isolation tests still green
- [ ] README or ADR updated
- [ ] "Done when" check demonstrated

---

## 9. What NOT to do

- Don't add Kafka, Redis or Go before Phase 4 or 5.
- Don't let Hibernate create or change tables (`ddl-auto` stays `validate`). Table changes go in `schema.sql`.
- Validate in two places: Bean Validation on request DTOs (clear 400s) and constraints in the database (last line of defence).
- Don't trust a user ID from the client. Ever.
- Don't use `double`, `float` or `String` for money.
- Don't call an LLM from the core path.
- Don't extract a service without a written reason.
- Don't skip ADRs. They become your interview material.

---

## 10. First-week checklist

1. [ ] Choose Maven or Gradle
2. [ ] Create repo, Spring Boot skeleton, Docker Compose with Postgres
3. [ ] Create module packages and the boundary test
4. [ ] Add `CurrentUser` interface and the dev-only implementation
5. [ ] Write the transaction JPA entity
6. [ ] Write the first isolation test (it will fail until M1 is built)
7. [ ] Write ADR 001: "Modulith first, extract later"

---

## 11. Resume outcomes to aim for

- Modular monolith with **enforced module boundaries**
- Multi-user data isolation with a test that proves it
- Idempotent ingestion with concurrency tests
- A parse and dedup pipeline with measured accuracy on a test corpus
- A documented, measured migration from modulith to one or more services
- Short ADRs explaining tradeoffs
