CREATE TABLE accountpal.accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL CHECK (name <> '' AND name = btrim(name)),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    usage TEXT NOT NULL DEFAULT 'CREDIT_AND_DEBIT'
        CHECK (usage IN ('CREDIT_ONLY', 'DEBIT_ONLY', 'CREDIT_AND_DEBIT'))
);

CREATE UNIQUE INDEX accounts_name_unique ON accountpal.accounts (lower(name));

CREATE TABLE accountpal.transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_date DATE NOT NULL,
    credit_account_id UUID NOT NULL REFERENCES accountpal.accounts (id) ON DELETE RESTRICT,
    debit_account_id UUID NOT NULL REFERENCES accountpal.accounts (id) ON DELETE RESTRICT,
    amount_in_paisa BIGINT NOT NULL CHECK (amount_in_paisa > 0),
    description TEXT NOT NULL DEFAULT ''
);

CREATE INDEX transactions_credit_account_date ON accountpal.transactions (credit_account_id, transaction_date);
CREATE INDEX transactions_debit_account_date ON accountpal.transactions (debit_account_id, transaction_date);
