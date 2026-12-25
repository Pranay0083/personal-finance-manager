CREATE TABLE app_user (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username text NOT NULL CHECK (username = btrim(username) AND username ~ '[^[:space:]]'),
    password_hash text NOT NULL CHECK (password_hash ~ '[^[:space:]]'),
    full_name text NOT NULL CHECK (full_name = btrim(full_name) AND full_name ~ '[^[:space:]]'),
    phone_number text NOT NULL CHECK (phone_number = btrim(phone_number) AND phone_number ~ '[^[:space:]]')
);

CREATE UNIQUE INDEX uq_user_email ON app_user (lower(username));

CREATE TABLE category (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES app_user ON DELETE RESTRICT,
    name text NOT NULL CHECK (name = btrim(name) AND name ~ '[^[:space:]]'),
    type text NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    is_custom boolean NOT NULL,
    -- Composite references enforce ownership even for direct database writes.
    CONSTRAINT uq_category_owner_id UNIQUE (user_id, id)
);

CREATE UNIQUE INDEX uq_category_owner_name ON category (user_id, lower(name));

CREATE TABLE financial_transaction (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES app_user ON DELETE RESTRICT,
    category_id bigint NOT NULL,
    amount numeric(19,2) NOT NULL CHECK (amount > 0 AND amount < 'Infinity'::numeric),
    transaction_date date NOT NULL,
    description text,
    CONSTRAINT fk_transaction_owned_category FOREIGN KEY (user_id, category_id)
        REFERENCES category (user_id, id) ON DELETE RESTRICT
);

CREATE INDEX ix_transaction_owner_date
    ON financial_transaction (user_id, transaction_date DESC, id DESC);
CREATE INDEX ix_transaction_owner_category_date
    ON financial_transaction (user_id, category_id, transaction_date DESC, id DESC);

CREATE TABLE monthly_category_summary (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES app_user ON DELETE RESTRICT,
    category_id bigint NOT NULL,
    month_start date NOT NULL CONSTRAINT ck_summary_month CHECK (extract(day FROM month_start) = 1 AND isfinite(month_start)),
    total_amount numeric(38,2) NOT NULL CHECK (total_amount > 0 AND total_amount < 'Infinity'::numeric),
    transaction_count bigint NOT NULL CONSTRAINT ck_summary_count CHECK (transaction_count > 0),
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_summary_period UNIQUE (user_id, month_start, category_id),
    CONSTRAINT fk_summary_owned_category FOREIGN KEY (user_id, category_id)
        REFERENCES category (user_id, id) ON DELETE RESTRICT
);

CREATE INDEX ix_summary_owner_category ON monthly_category_summary (user_id, category_id);

CREATE TABLE savings_goal (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES app_user ON DELETE RESTRICT,
    goal_name text NOT NULL CHECK (goal_name ~ '[^[:space:]]'),
    target_amount numeric(19,2) NOT NULL CHECK (target_amount > 0 AND target_amount < 'Infinity'::numeric),
    start_date date NOT NULL,
    target_date date NOT NULL,
    CONSTRAINT ck_goal_period CHECK (start_date < target_date)
);

CREATE INDEX ix_goal_owner_id ON savings_goal (user_id, id);

CREATE TABLE savings_goal_history (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    goal_id bigint NOT NULL REFERENCES savings_goal ON DELETE CASCADE,
    event_type text NOT NULL,
    old_target_amount numeric(19,2) CHECK (old_target_amount > 0 AND old_target_amount < 'Infinity'::numeric),
    new_target_amount numeric(19,2) NOT NULL CHECK (new_target_amount > 0 AND new_target_amount < 'Infinity'::numeric),
    old_target_date date,
    new_target_date date NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_history_transition CHECK (
        (event_type = 'CREATED' AND old_target_amount IS NULL AND old_target_date IS NULL)
        OR
        (event_type = 'UPDATED' AND old_target_amount IS NOT NULL AND old_target_date IS NOT NULL
            AND (old_target_amount <> new_target_amount OR old_target_date <> new_target_date))
    )
);

CREATE INDEX ix_history_goal_id ON savings_goal_history (goal_id, id DESC);
