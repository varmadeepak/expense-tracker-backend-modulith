# @Transactional: Q&A

**Date:** 2026-12-12 · **Context:** Assignment 02 (M1), before implementing Part 3 (`update` / `delete` / `create` in `TransactionServiceImpl`)

## Scorecard

| # | Topic | My answer | Result |
|---|---|---|---|
| 1 | What it does | Implements atomicity: complete the transaction or roll back | ⚠️ Partly right |
| 2 | `update` without `save()` | Change doesn't reach the DB | ❌ It does (dirty checking) |
| 3 | Read-only list method | Wouldn't add it | ⚠️ Works, but `readOnly = true` is better |
| 4 | Rollback rules | Rolls back only on checked exceptions | ❌ The opposite |
| 5 | Self-invocation | Doesn't run in a transaction (unsure why) | ✅ Right |
| 6 | Propagation | No idea | 🆕 Learn |
| 7 | `save()` with an assigned id | Inserts by default | ⚠️ It merges: SELECT + INSERT |

---

## Q5 first: how @Transactional works underneath (the proxy)

**Question.** `importAll` (no annotation) calls `createOne` (`@Transactional`) in the same class. A controller calls `importAll`. Does `createOne` run in a transaction?

**My answer.** It doesn't run inside a transaction, I think, but I'm not sure how it works.

**Explanation.** ✅ Correct. Spring doesn't inject the real bean. At startup it creates a **proxy** (a generated subclass that wraps the bean) and injects that instead:

```
Controller ──calls──► [ Proxy ]  ──────────────► [ real TransactionServiceImpl ]
                       1. begin transaction          runs the method body
                       2. call real method  ───────►
                       3. commit / rollback ◄─────── returns or throws
```

The transaction logic lives **only in the proxy**. Inside the class, `createOne(r)` means `this.createOne(r)`. `this` is the real object, so the call never passes through the proxy, and `@Transactional` is **silently ignored**. There's no error or warning.

**Fixes, best first:**
- **Put `@Transactional` on `importAll`.** The whole batch is one transaction: all rows commit or none do.
- **Move `createOne` into a different bean.** The call then crosses a proxy, so each item gets its own transaction. Use this when one bad row shouldn't undo the others.
- **Use `TransactionTemplate`:** `txTemplate.execute(status -> ...)`.
- Injecting the bean into itself (`@Lazy` self-reference) also works, but it's a hack.

**The same proxy rule causes these silent failures:**
- `@Transactional` on a **`private`** or **`final`** method does nothing, because the generated subclass can't override it.
- **Catching the exception inside the method:** the proxy never sees it, so it commits.

---

## Q1: What does @Transactional do?

**My answer.** It basically implements the atomicity part of ACID: complete the transaction, otherwise abort and roll back.

**Explanation.** ⚠️ Atomicity is the main purpose, but the steps matter for the other answers. When the proxy's method is called:

1. It gets a DB connection from the pool and turns off auto-commit, which effectively starts a transaction (`BEGIN`).
2. It **binds that connection and a Hibernate session** (the *persistence context*) to the current thread. Every repository call inside the method reuses them.
3. The method runs.
4. **It returns normally:** Hibernate **flushes** (writes pending changes as SQL), then the transaction **commits**.
5. **It throws:** the transaction **rolls back**, but only for certain exceptions (see Q4).
6. The session closes. Any entities loaded are now **detached**: Hibernate stops tracking them.

Key point: the transaction also decides **how long Hibernate tracks your entities**. That's what Q2 depends on.

---

## Q2: `update` with no `save()`

**Question.**
```java
@Transactional
public TransactionDto update(UUID id, UpdateTransactionRequest request) {
    TransactionEntity entity = transactionRepository.findByIdAndUserId(id, me).orElseThrow(...);
    entity.setAmount(request.amount());
    entity.setMerchant(request.merchant());
    return toDto(entity);
}
```
Does the new amount reach the database? Why? What changes without `@Transactional`?

**My answer.** I think it doesn't reach the database.

**Explanation.** ❌ **With `@Transactional`, the change is saved.** This is called **dirty checking**:
- `findByIdAndUserId` loads the entity into the persistence context. Hibernate keeps a **snapshot** of its original values, and the entity is now **managed**.
- `setAmount(...)` changes the Java object.
- At commit, Hibernate compares each managed entity with its snapshot. The amount differs, so it runs `UPDATE transactions SET ... WHERE id = ?`.
- `@UpdateTimestamp` sets `updatedAt` during that flush.

**Without `@Transactional`, the change is lost.** The repository call runs in its own short transaction, which ends when `findByIdAndUserId` returns. With `open-in-view=false` the session closes then too, so the entity is detached. The setters change a Java object nobody is tracking, so no UPDATE runs. You'd still return a DTO showing the new values, so the bug looks like it works until you `GET` the transaction again.

**Takeaway:** `update` needs `@Transactional` and doesn't need `save()`. Calling `save()` wouldn't break anything, but it does nothing useful.

---

## Q3: Should read-only `listTransactions` have @Transactional?

**My answer.** No, I wouldn't add it.

**Explanation.** ⚠️ It works without it, but `@Transactional(readOnly = true)` does real work:
- **Hibernate skips dirty-check snapshots.** It sets the flush mode to manual and doesn't store "before" copies. That means less memory and CPU.
- **The JDBC connection is marked read-only.** Postgres rejects writes, so an accidental setter call fails loudly instead of quietly writing.
- **It can route to a read replica**, with a routing data source.
- **It documents intent.**

A common style is `@Transactional(readOnly = true)` on the **class**, with plain `@Transactional` on write methods. The method-level annotation overrides the class-level one.

---

## Q4: Rollback rules

**Question.** You save, then a later line throws. Is the insert rolled back for (a) `ValidationFailedException`, and (b) a checked `IOException`?

**My answer.** I think rollback works only for checked exceptions.

**Explanation.** ❌ It's the opposite. By default, Spring rolls back **only on unchecked exceptions** (`RuntimeException`, `Error`). **Checked exceptions commit.**
- **(a)** `ValidationFailedException` extends `RuntimeException`, so it **rolls back**.
- **(b)** `IOException` is checked, so the transaction **commits**, and the insert stays even though the method failed.

**Why:** an old EJB convention. A checked exception was seen as an expected business outcome the caller handles, so the work so far is kept. An unchecked one was seen as a bug or system failure, so everything is undone.

**If you need it:** `@Transactional(rollbackFor = Exception.class)` also rolls back on checked exceptions. `noRollbackFor = ...` does the reverse.

---

## Q6: Propagation

**Question.** A's `@Transactional` method calls B's method, annotated `@Transactional(propagation = REQUIRES_NEW)`. How many transactions are there? If B succeeds and then A throws, what happens to B's writes? Give a use case.

**My answer.** No idea.

**Explanation.** 🆕 Propagation decides what happens when a transactional method is called **while a transaction is already running**.

| Propagation | Behaviour |
|---|---|
| **`REQUIRED`** (default) | Join the existing transaction, or start one if there isn't one. |
| **`REQUIRES_NEW`** | Pause the outer transaction and start a separate one **on a second connection**. It commits or rolls back on its own. |
| `MANDATORY` | Must be called inside a transaction, otherwise it throws. |
| `SUPPORTS` / `NOT_SUPPORTED` / `NEVER` | Join if one exists / pause any transaction / throw if one exists. |
| `NESTED` | Uses a savepoint inside the same transaction. It can roll back only its own part. |

**Answers:**
- **There are 2 transactions.** A's transaction is paused while B's runs.
- **B's writes stay committed** even if A throws later. A's rollback can't undo them.
- **Use case:** an audit or failure log that must be kept even when the main operation fails. In Phase 2 ingestion: record "parse failed for this SMS" in `REQUIRES_NEW` while the main import rolls back.

**Traps:**
- **With `REQUIRES_NEW`:** each call holds a **second** connection while the first is paused. Under load, the connection pool (HikariCP) can run out, and requests end up waiting on each other. Also, B can't see A's uncommitted rows.
- **With `REQUIRED`:** B joins A's transaction, throws a runtime exception, and A catches it and carries on. The shared transaction is already marked **rollback-only**. When A tries to commit, you get `UnexpectedRollbackException`. Catching the exception doesn't save the transaction.

---

## Q7: `save()` when you assign the id yourself

**Question.** `create` sets `id(UUID.randomUUID())` before `save()`. How does `save()` choose between INSERT and UPDATE, and what SQL runs?

**My answer.** I think it inserts by default, otherwise we'd need an upsert method.

**Explanation.** ⚠️ `SimpleJpaRepository.save()` does this:
```java
if (entityInformation.isNew(entity)) em.persist(entity);   // INSERT
else                                 return em.merge(entity); // SELECT, then INSERT or UPDATE
```
`isNew` checks a few things in order:
- If there's a `@Version` field: it's new when the version is `null`.
- Otherwise: it's new when the **id is `null`**.

The id is already set, so `isNew` returns false and `save()` calls **`merge`**. Merge first runs `SELECT ... WHERE id = ?`, finds nothing, then runs the INSERT. **You get 2 queries instead of 1.** It still works, which is why this is easy to miss. You can see both with `spring.jpa.show-sql=true`.

**Side effects:**
- **`merge` returns a different, managed copy.** The object you passed in stays detached. Use the returned instance.
- **An id collision would silently UPDATE an existing row** instead of failing.

**Ways to get a single INSERT:**
1. **`@Version Long version`.** A new entity has `version == null`, so `persist` is used. It also gives **optimistic locking**: if two requests update the same transaction at once, the second fails instead of silently overwriting the first. Needs a column in `schema.sql`. (Recommended.)
2. **Implement `Persistable<UUID>`** with your own `isNew()` flag.
3. **`@GeneratedValue`:** JPA generates the id, so it's `null` before saving. The catch is you don't know the id before calling `save`.

---

## Check yourself (not answered yet)

1. You remove `@Transactional` from `update` and add `transactionRepository.save(entity)` after the setters. Does the update now persist? What SQL runs?
2. `delete` loads the entity, then calls `transactionRepository.delete(entity)`. Does it need `@Transactional`? Think about what state the entity is in when `delete` receives it.
3. `create` calls `save()` and then throws `ValidationFailedException` on the next line. Is there a row in the database afterwards, with and without `@Transactional` on `create`?

**My answers:**

1.
2.
3.

---

## One-line summary to remember

`@Transactional` works through a **proxy**, so it's silently skipped for self-calls and private methods. While it runs, a **persistence context** tracks loaded entities and writes any changes at commit (**dirty checking**). By default it rolls back only on **unchecked** exceptions. Use **`readOnly = true`** for reads. **`REQUIRES_NEW`** is a separate transaction on its own connection.
