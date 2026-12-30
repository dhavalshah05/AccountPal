CREATE TABLE accountpal.sms_imports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    fingerprint TEXT NOT NULL,
    payment_ref TEXT,
    received_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    status TEXT NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('QUEUED','REVIEW','APPROVED','IGNORED')),
    payload BYTEA,
    retrying BOOLEAN NOT NULL DEFAULT FALSE,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt TIMESTAMPTZ NOT NULL DEFAULT now(),
    expense_date DATE,
    amount BIGINT CHECK (amount > 0),
    source TEXT,
    merchant TEXT,
    UNIQUE (user_id, fingerprint),
    UNIQUE (user_id, payment_ref)
);

CREATE INDEX sms_due ON accountpal.sms_imports(next_attempt) WHERE status = 'QUEUED';

CREATE TABLE accountpal.sms_mappings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    kind TEXT NOT NULL CHECK (kind IN ('SOURCE','MERCHANT')),
    label TEXT NOT NULL,
    account_id UUID NOT NULL,
    FOREIGN KEY (user_id, account_id) REFERENCES accountpal.accounts(user_id, id),
    UNIQUE (user_id, kind, label)
);
