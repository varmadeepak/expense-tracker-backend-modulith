-- =====================================================================
-- Database schema: the single source of truth for all tables.
--
-- Runs on EVERY startup (spring.sql.init.mode=always), so every
-- statement must be safe to re-run (IF NOT EXISTS).
--
-- IF NOT EXISTS never alters an existing table. To change a table
-- locally: edit it here, then reset the DB (docker compose down -v)
-- or apply an ALTER TABLE by hand.
--
-- All tables live in the default "public" schema with plain names.
-- Tables are grouped below by feature. user_id is a plain UUID with no
-- foreign key (users come later), which also eases a future split.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Categories (before transactions, because transactions point to them)
-- ---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS categories (
    id          UUID         PRIMARY KEY,
    user_id     UUID         NOT NULL,
    name        VARCHAR(100) NOT NULL,
    parent_id   UUID,                        -- NULL = top-level. Max 2 levels (ADR 004): a parent must be top-level
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted_at  TIMESTAMPTZ,                 -- soft delete: NULL = live

    CONSTRAINT categories_parent_fk
        FOREIGN KEY (parent_id) REFERENCES categories (id),
    CONSTRAINT categories_name_not_blank
        CHECK (length(btrim(name)) > 0),
    CONSTRAINT categories_not_own_parent
        CHECK (parent_id IS NULL OR parent_id <> id)
);

-- One live category per name per user, ignoring case ("Food" and "food" are the same).
-- Deleted rows don't block reusing a name.
CREATE UNIQUE INDEX IF NOT EXISTS categories_user_name_uq
    ON categories (user_id, lower(name))
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS categories_user_idx
    ON categories (user_id);

-- ---------------------------------------------------------------------
-- Transactions
-- ---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS transactions (
    id                UUID           PRIMARY KEY,
    user_id           UUID           NOT NULL,
    amount            NUMERIC(19, 4) NOT NULL,
    currency          VARCHAR(3)     NOT NULL,
    occurred_at       TIMESTAMPTZ    NOT NULL,
    merchant          VARCHAR(255),
    payment_method    VARCHAR(20)    NOT NULL,
    capture_source    VARCHAR(30)    NOT NULL,
    source_reference  VARCHAR(255),
    idempotency_key   VARCHAR(100)   NOT NULL,    -- client-chosen, unique per user among live rows (index below)
    request_hash      VARCHAR(64)    NOT NULL,    -- SHA-256 of the create request, to tell a replay from a conflict
    status            VARCHAR(20)    NOT NULL,
    category_id       UUID,                       -- optional; must be one of the owner's categories (checked in the service)
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL,
    deleted_at        TIMESTAMPTZ,                -- soft delete: NULL = live, set = deleted by user

    CONSTRAINT transactions_category_fk
        FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT transactions_amount_positive
        CHECK (amount > 0),
    CONSTRAINT transactions_currency_iso
        CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT transactions_payment_method_valid
        CHECK (payment_method IN ('CARD', 'UPI', 'CASH', 'TRANSFER', 'UNKNOWN')),
    CONSTRAINT transactions_capture_source_valid
        CHECK (capture_source IN ('MANUAL', 'ANDROID_NOTIFICATION', 'SHARED_TEXT', 'SHARED_IMAGE', 'CSV')),
    CONSTRAINT transactions_status_valid
        CHECK (status IN ('PENDING', 'CONFIRMED', 'REVERSED', 'IGNORED'))
    -- idempotency_key uniqueness is a partial index below, not a table constraint
);

-- One idempotency key per user among live rows. Deleted rows don't block reusing the key.
CREATE UNIQUE INDEX IF NOT EXISTS transactions_user_idempotency_key_uq
    ON transactions (user_id, idempotency_key)
    WHERE deleted_at IS NULL;

-- Most queries are "my transactions in a date range".
CREATE INDEX IF NOT EXISTS transactions_user_occurred_at_idx
    ON transactions (user_id, occurred_at);

-- ---------------------------------------------------------------------
-- Budgets (M5, ADR 006). Two tables on purpose: the overall limit and the per-category limit.
-- One monthly limit per currency; the same limit applies to every month. Hard delete (it is
-- configuration, not ledger data), so a plain unique constraint is enough.
-- ---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS user_budgets (
    id            UUID           PRIMARY KEY,
    user_id       UUID           NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    limit_amount  NUMERIC(19, 4) NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL,

    CONSTRAINT user_budgets_user_currency_uq UNIQUE (user_id, currency),
    CONSTRAINT user_budgets_limit_positive CHECK (limit_amount > 0),
    CONSTRAINT user_budgets_currency_iso CHECK (currency ~ '^[A-Z]{3}$')
);

CREATE TABLE IF NOT EXISTS category_budgets (
    id            UUID           PRIMARY KEY,
    user_id       UUID           NOT NULL,
    category_id   UUID           NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    limit_amount  NUMERIC(19, 4) NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL,

    CONSTRAINT category_budgets_category_fk FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT category_budgets_user_category_currency_uq UNIQUE (user_id, category_id, currency),
    CONSTRAINT category_budgets_limit_positive CHECK (limit_amount > 0),
    CONSTRAINT category_budgets_currency_iso CHECK (currency ~ '^[A-Z]{3}$')
);
