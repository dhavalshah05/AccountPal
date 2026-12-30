-- After V4, paste the Google user ID from Profile between the quotes and run the entire block.
DO $$
DECLARE
    owner_google_id CONSTANT text := '';
    accounts_assigned bigint;
    transactions_assigned bigint;
BEGIN
    IF owner_google_id = '' OR owner_google_id <> btrim(owner_google_id) THEN
        RAISE EXCEPTION 'Paste the Google user ID from AccountPal Profile into owner_google_id.';
    END IF;

    UPDATE accountpal.accounts SET user_id = owner_google_id WHERE user_id IS NULL;
    GET DIAGNOSTICS accounts_assigned = ROW_COUNT;

    UPDATE accountpal.transactions SET user_id = owner_google_id WHERE user_id IS NULL;
    GET DIAGNOSTICS transactions_assigned = ROW_COUNT;

    ALTER TABLE accountpal.accounts VALIDATE CONSTRAINT accounts_user_required;
    ALTER TABLE accountpal.transactions VALIDATE CONSTRAINT transactions_user_required;
    RAISE NOTICE 'Assigned % accounts and % transactions.', accounts_assigned, transactions_assigned;
END;
$$;
