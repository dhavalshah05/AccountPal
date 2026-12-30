ALTER TABLE accountpal.accounts
    ADD COLUMN account_type TEXT
    CHECK (account_type IN ('ASSET', 'LIABILITY', 'INCOME', 'EXPENSE', 'EQUITY'));
