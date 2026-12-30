-- Existing rows stay unclaimed until the owner runs db/manual/assign_existing_ledger.sql.
-- NOT VALID enforces ownership on new writes while allowing that one-time backfill.
ALTER TABLE accountpal.accounts
    ADD COLUMN user_id TEXT,
    ADD CONSTRAINT accounts_user_required CHECK (user_id IS NOT NULL AND btrim(user_id) <> '') NOT VALID,
    ADD CONSTRAINT accounts_user_and_id_unique UNIQUE (user_id, id);

CREATE UNIQUE INDEX accounts_user_name_unique ON accountpal.accounts (user_id, lower(name));
DROP INDEX accountpal.accounts_name_unique;

ALTER TABLE accountpal.transactions
    ADD COLUMN user_id TEXT,
    ADD CONSTRAINT transactions_user_required CHECK (user_id IS NOT NULL AND btrim(user_id) <> '') NOT VALID,
    ADD CONSTRAINT transactions_credit_account_owner
        FOREIGN KEY (user_id, credit_account_id) REFERENCES accountpal.accounts (user_id, id),
    ADD CONSTRAINT transactions_debit_account_owner
        FOREIGN KEY (user_id, debit_account_id) REFERENCES accountpal.accounts (user_id, id);

CREATE INDEX transactions_user_date ON accountpal.transactions (user_id, transaction_date)
    WHERE deleted_at IS NULL;
