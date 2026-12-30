-- Shared text, older imports and messages with payment references have no receipt time.
ALTER TABLE accountpal.sms_imports
    ADD COLUMN received_at_millis BIGINT CHECK (received_at_millis > 0),
    DROP CONSTRAINT sms_imports_user_id_fingerprint_key;

CREATE UNIQUE INDEX sms_imports_unique_delivery
    ON accountpal.sms_imports (user_id, fingerprint, COALESCE(received_at_millis, 0));
