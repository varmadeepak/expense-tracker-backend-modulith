# Assignment 01: M1 Foundations

**Assigned:** 2026-12-05 · **Planned for:** 2026-12-06 · **Time box:** ~2 hours

**Goal:** lay the groundwork for M1 (transaction CRUD with correct money and ownership): identity, the entity, and clean error responses.

---

## Part 0: Knowledge check (15 min)

Answer in your own words before writing code. Short answers are fine.

1. What does `@Profile("dev")` do on a bean? What happens at startup when a bean needs a `CurrentUser` and no profile provides one?
2. Why does `TransactionService` have no `userId` parameter? What would go wrong if the client sent `userId` in the request body?
3. Why `BigDecimal` and not `double` for money? What does `@Column(precision = 19, scale = 4)` mean?
4. A user asks for a transaction that exists but belongs to someone else. Should the API return **403** or **404**, and why?
5. Why should the JPA entity never leave `transaction.internal`?

**Answers:** Q1–Q2 were worked out in discussion. Q3–Q5 were written by Claude as reference notes.

**1. `@Profile("dev")`**

- The bean is created **only when the `dev` profile is active**. In any other profile the class is ignored, as if it didn't exist.
- If a bean (e.g. `TransactionServiceImpl`) needs a `CurrentUser` and no active profile provides one, there is **no fallback**. Spring **refuses to start**:
  > Parameter 0 of constructor in TransactionServiceImpl required a bean of type 'CurrentUser' that could not be found.
- That is the goal. The dev version trusts a header, which is insecure. A deployment without real auth fails loudly instead of silently running with the fake one.

**2. No `userId` parameter on `TransactionService`**

- The owner must come from **who is actually calling** (verified on the server), never from what the client **claims**.
- If the client sent `userId`, anyone could change it in Postman (`"userId": "<deepak's id>"`) and read, edit or delete another user's data. This is Broken Object Level Authorization, OWASP API Security #1.
- The service asks `CurrentUser` instead. Today that's the dev header (`DevCurrentUser`). In Phase 3 it's the verified JWT. Only that one class changes.

**3. `BigDecimal`, not `double`, and `precision = 19, scale = 4`**

- `double` is **binary floating point**. It can't represent most decimal fractions exactly: `0.1 + 0.2 = 0.30000000000000004`. Over many additions, totals drift by paise, and money must add up exactly.
- `BigDecimal` stores **exact decimal digits** (an integer plus a scale), so `0.1 + 0.2 = 0.3` exactly. Rounding only happens when you explicitly ask for it, with a `RoundingMode`.
- `precision = 19` → at most **19 digits in total**. `scale = 4` → **4 of them after the decimal point**. So up to 15 digits before the point and 4 after, e.g. `999999999999999.9999`. In Postgres this is `NUMERIC(19,4)`.
- Why 4 decimals when INR uses 2: headroom for currencies with 3 decimals (e.g. KWD) and for intermediate values such as splitting a bill three ways, without losing precision.
- Related: `String` is also wrong for money (no arithmetic, no validation), so the plan says never `double`, `float` or `String`.

**4. Another user's transaction: 404, not 403**

- **404 Not Found.**
- 403 means "it exists, but you can't have it". That **confirms the ID exists**, which leaks information: an attacker can probe IDs and learn which ones are real.
- 404 makes "belongs to someone else" **indistinguishable** from "doesn't exist". From the caller's point of view, another user's data simply isn't there.
- It also falls out naturally from the code: `findByIdAndUserId(id, me)` returns empty for both cases, and empty → 404. One code path, no special case.
- 403 is right when the resource is legitimately visible but the action isn't allowed (e.g. a viewer trying to delete in a shared budget). That's not our case.

**5. The JPA entity never leaves `transaction.internal`**

- **It keeps the API independent of the table.** Callers (HTTP clients, `insights`, `ingestion`) get `TransactionDto`. You can rename a column or restructure the entity without breaking any of them. Only the mapping inside the module changes.
- **It protects module boundaries.** If `insights` held entities, it would depend on `transaction`'s database design, which is exactly the coupling the modulith rules forbid and what would make extracting a service later painful.
- **It avoids leaking data.** Serializing an entity straight to JSON exposes every field, including `userId`, `idempotencyKey` and anything added later.
- **It avoids accidental writes.** An entity is "managed": changing a field inside a transaction can silently update the database. A DTO is just data.
- **It avoids lazy-loading surprises.** Touching an unloaded relation outside the transaction throws `LazyInitializationException`, or triggers extra queries.
- The boundary test enforces the first two: another module importing `transaction.internal.TransactionEntity` fails `ModularityTests`.

> **Self-check:** before moving on, try explaining Q3 and Q4 out loud in your own words without looking. If you can't, ask Claude to quiz you on them.

---

## Part 1: Dev `CurrentUser` (30 min)

Build a `CurrentUser` implementation that exists only in the `dev` profile.

- Put it in `common` or `users.internal`, and be ready to say why you picked that location.
- It reads the user ID from an `X-Dev-User` request header, falling back to a fixed UUID from `application-dev.properties`.
- Make local runs use the `dev` profile.

**Done when:**
- [ ] The app starts with the `dev` profile.
- [ ] Once something injects `CurrentUser`, the app **fails to start** without the `dev` profile. Temporarily inject it into `TransactionServiceImpl` to prove this.

---

## Part 2: Transaction entity and repository (45 min)

> **Update (2026-12-06):** the table is now defined in `app/src/main/resources/schema.sql` (source of truth, `ddl-auto=validate`).
> Your entity must **match that table exactly**: column names, types and nullability. Read `schema.sql` first.

In `transaction.internal`, create `TransactionEntity` with every field from `plan.md` section 5:

- `amount` → `BigDecimal`, precision 19, scale 4
- `currency` → 3 characters
- `occurredAt` → timestamp with timezone
- enums stored as **strings**, not numbers. Know why.
- `userId` → `UUID`, not null
- `createdAt` / `updatedAt` filled in automatically. Find out how.
- table name `transactions`

Then create `TransactionRepository` with only user-scoped methods:

- `findByIdAndUserId`
- one to list a user's transactions between two dates, paginated

**Done when:**
- [ ] Every entity field maps to a column in `schema.sql` (check names like `occurred_at`, and types like `numeric(19,4)` → `BigDecimal`).
- [ ] The app starts. With `ddl-auto=validate`, Hibernate refuses to start if any field doesn't match a column (e.g. `Schema validation: missing column [occured_at]`).

---

## Part 3: Validation errors in `ApiError` format (20 min)

Extend `GlobalExceptionHandler` so a bad request returns:

```json
{
  "code": "VALIDATION_FAILED",
  "message": "...",
  "fieldErrors": [ { "field": "amount", "reason": "must be greater than 0" } ]
}
```

**Done when:**
- [ ] `POST /api/transactions` with `{"amount": -5, "currency": "inr"}` returns 400 with field errors for `amount`, `currency`, `occurredAt` and `paymentMethod`.

---

## Part 4: Wrap up (10 min)

- [ ] `./mvnw test` passes. The boundary test must still be green.
- [ ] Commit with a clear message.

### Stretch goal

- [ ] Start the **isolation test**: user A creates a transaction, user B tries to GET it, and expects 404. It will fail until the service is implemented, which is fine.

---

## Rules

- You write the code. If you're stuck for more than 10 minutes, ask Claude for a **hint**, not the answer.
- When done, ask Claude to review the code against each "done when."

## Notes / questions that came up

-
