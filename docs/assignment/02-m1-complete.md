# Assignment 02: Finish M1 (Transaction CRUD with correct money and ownership)

**Assigned:** 2026-12-06 · **Time box:** ~2 hours · **Prerequisite:** Assignment 01 committed

**Goal:** make the four endpoints actually work, add the list endpoint, and prove the M1 "done when" from `plan.md` with tests:

- amounts round-trip exactly
- user A cannot read, update or delete user B's transactions
- invalid input is rejected with clear errors (done in Assignment 01)

---

## Part 0: Knowledge check (10 min)

Answer in your own words **before** coding. Claude will check them.

1. What does `@Transactional` do? Why does `update` need it, but a single `save()` of a new entity doesn't strictly need it?
2. Inside a `@Transactional` method you load an entity and change a field, without calling `save()`. Is the change saved? Why?
3. `common` may not depend on any other module. So how can `GlobalExceptionHandler` (in `common`) turn a "transaction not found" into a 404?
4. Should delete be a **hard delete** (row removed) or a **soft delete** (row kept, marked deleted)? Give one argument for each, then pick one.
5. Why shouldn't a REST endpoint return Spring's `Page<T>` object directly as JSON?

**My answers:**

1.
2.
3.
4.
5.

---

## Part 1: Entity cleanup (15 min)

Fix the review points left from Assignment 01 in `TransactionEntity`:

- [ ] Remove the class-level `@Setter` and `@AllArgsConstructor`.
- [ ] Add a **static factory**, e.g. `TransactionEntity.create(UserId owner, CreateTransactionRequest req)`, that:
  - generates the `id`
  - sets `status = PENDING` and `captureSource = MANUAL`
  - copies the editable fields
- [ ] Add a method for edits, e.g. `updateDetails(UpdateTransactionRequest req)`, that changes **only** the editable fields (never `id`, `userId`, `status`, `captureSource`).
- [ ] Make `idempotencyKey` consistent with `schema.sql` (nullable until M2).
- [ ] Make the class package-private.

**Done when:** nothing outside the entity can change `id` or `userId`, and the app still starts (`ddl-auto=validate` passes).

---

## Part 2: Entity → DTO mapping (10 min)

- [ ] Add one place that converts `TransactionEntity` → `TransactionDto`. Either a `toDto()` method on the entity or a small mapper class in `transaction.internal`. Pick one and know why.
- [ ] `TransactionDto` must **not** expose `userId` or `idempotencyKey`.

**Done when:** the service never builds a `TransactionDto` by hand in more than one place.

---

## Part 3: Implement the service + 404 (35 min)

In `TransactionServiceImpl`, inject `TransactionRepository` next to `CurrentUser` and implement:

| Method | Behaviour |
|---|---|
| `create` | factory → `save` → DTO. Returns **201** with a `Location` header (the controller already does this). |
| `get` | `findByIdAndUserId(id, me)` → DTO, or **404** |
| `update` | find (or 404) → `updateDetails` → DTO. Think about whether you need `save()`. |
| `delete` | find (or 404) → delete (or soft-delete, per your Part 0 decision) → **204** |

- [ ] Every repository call uses `currentUser.currentUserId()`. No exceptions.
- [ ] Create a `NotFoundException` in `common.error` and map it to **404** `ApiError` (`code: "NOT_FOUND"`) in `GlobalExceptionHandler`.
- [ ] Use `@Transactional` where needed (see Part 0, Q1 and Q2).
- [ ] Bonus: map a bad UUID in the path (`/api/transactions/abc`) to 400. Which exception is it? (Hint: Assignment 01, Level 3.)

**Done when** (manual check with curl, as user A, then user B via `X-Dev-User`):

- [ ] create → 201, get → 200 with the same data
- [ ] update → 200 with the new values, and `updatedAt` changed
- [ ] delete → 204, then get → 404
- [ ] user B doing get, update or delete on user A's id → **404** every time

---

## Part 4: List endpoint (20 min)

`GET /api/transactions?from=...&to=...&page=0&size=20`

- [ ] Uses the repository's `findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan`.
- [ ] `from` and `to` are `OffsetDateTime` query params. Decide what happens when they're missing (required? default to the current month?).
- [ ] Reject `from >= to` with a 400.
- [ ] Cap `size` (e.g. max 100) so nobody can request a million rows.
- [ ] Return your own small page DTO (e.g. `items`, `page`, `size`, `totalItems`, `totalPages`), not Spring's `Page` (see Part 0, Q5).
- [ ] Sort newest first (`occurredAt` descending).

**Done when:** creating 3 transactions and listing with `size=2` gives 2 items, `totalItems = 3` and `totalPages = 2`, and a range that excludes one of them returns only the others.

---

## Part 5: Prove M1 with tests (25 min)

Create `TransactionApiTests` (`@SpringBootTest` + MockMvc + Testcontainers + `@ActiveProfiles("dev")`).

> Hint: in Spring Boot 4, `@AutoConfigureMockMvc` moved packages. Let the IDE find it, and check the import is from `org.springframework.boot`.

- [ ] **Money round-trip:** create with amount `"0.1"`, then another with `"0.2"`. Read both back and assert they're exactly `0.1000` / `0.2000` (compare `BigDecimal` with `compareTo`, not `equals`. Know why.)
- [ ] **Awkward decimal:** `"12345678901234.5678"` round-trips unchanged.
- [ ] **Isolation test:** user A creates a transaction. User B (`X-Dev-User: <B>`) does get, update and delete on it → all **404**. Then user A can still get it, unchanged.
- [ ] **Not found:** random UUID → 404 with `code: "NOT_FOUND"`.

**Done when:** `./mvnw test` is green, including `ModularityTests`.

---

## Part 6: Wrap up (5 min)

- [ ] `./mvnw test` passes.
- [ ] Commit. Suggested message: `M1: transaction CRUD with ownership, list endpoint and isolation test`
- [ ] Optionally tag it `m1`.

### Stretch goals

- [ ] Write a short ADR in `docs/adr/` for your hard vs soft delete decision (Part 0, Q4).
- [ ] Map `DataIntegrityViolationException` (a database constraint failure) to something better than 500.

---

## Rules

- You write the code. Stuck for more than 10 minutes → ask Claude for a **hint**, not the answer.
- Send Claude your Part 0 answers first.
- When done, ask Claude to review against each "done when".

## Notes / questions that came up

-
