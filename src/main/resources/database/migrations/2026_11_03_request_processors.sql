-- @statement-separator: EOF
-- Add stable identities for primary request processors; retain processed_by as the API/history snapshot.
-- Run with psql -v ON_ERROR_STOP=1. Repeatable, additive, no automatic attribution of old usernames.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';
DO $migration$
DECLARE
    request_table text;
    short_name text;
    fk_name text;
    column_number smallint;
    user_id_number smallint;
    existing_fk record;
BEGIN
    SELECT attnum INTO STRICT user_id_number FROM pg_attribute
        WHERE attrelid = 'public.users'::regclass AND attname = 'id' AND NOT attisdropped;
    FOR request_table, short_name IN SELECT * FROM (VALUES
        ('registrations', 'registration'), ('room_transfer_requests', 'transfer'),
        ('room_checkout_requests', 'checkout'), ('support_maintenance_requests', 'maintenance')
    ) AS requests(table_name, short_name)
    LOOP
        EXECUTE format('ALTER TABLE public.%I ADD COLUMN IF NOT EXISTS processed_by_user_id varchar(36)', request_table);
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = request_table
                AND column_name = 'processed_by_user_id' AND data_type = 'character varying'
                AND character_maximum_length = 36 AND is_nullable = 'YES') THEN
            RAISE EXCEPTION 'Unexpected processor column on %; migration rolled back', request_table;
        END IF;
        SELECT attnum INTO STRICT column_number FROM pg_attribute
            WHERE attrelid = format('public.%I', request_table)::regclass
            AND attname = 'processed_by_user_id' AND NOT attisdropped;
        fk_name := 'fk_' || short_name || '_processor_user';
        SELECT * INTO existing_fk FROM pg_constraint
            WHERE conrelid = format('public.%I', request_table)::regclass AND conname = fk_name;
        IF FOUND THEN
            IF existing_fk.contype <> 'f' OR existing_fk.confrelid <> 'public.users'::regclass
                    OR existing_fk.conkey <> ARRAY[column_number] OR existing_fk.confkey <> ARRAY[user_id_number]
                    OR existing_fk.confdeltype NOT IN ('a', 'r') THEN
                RAISE EXCEPTION 'Unexpected processor FK %; migration rolled back', fk_name;
            END IF;
        ELSE
            EXECUTE format('ALTER TABLE public.%I ADD CONSTRAINT %I FOREIGN KEY (processed_by_user_id) REFERENCES public.users(id) ON DELETE RESTRICT NOT VALID', request_table, fk_name);
        END IF;
        EXECUTE format('ALTER TABLE public.%I VALIDATE CONSTRAINT %I', request_table, fk_name);
        EXECUTE format('CREATE INDEX IF NOT EXISTS %I ON public.%I (processed_by_user_id)', 'idx_' || short_name || '_processor', request_table);
    END LOOP;
END
$migration$;
COMMIT;

-- Old rows intentionally keep their username snapshot and a NULL account link.
-- A present-day username match alone cannot prove a historical identity after rename/reuse.
-- Rollback application code without dropping these nullable columns; no data restoration is needed.
