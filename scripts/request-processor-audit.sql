-- Read-only release audit. Contains no user names, IDs or request contents in its output.
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout = '15s';
DO $validation$
DECLARE request_table text; short_name text; mismatches bigint;
BEGIN
    FOR request_table, short_name IN SELECT * FROM (VALUES
        ('registrations','registration'), ('room_transfer_requests','transfer'),
        ('room_checkout_requests','checkout'), ('support_maintenance_requests','maintenance')
    ) AS requests(table_name, short_name)
    LOOP
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema='public' AND table_name=request_table AND column_name='processed_by_user_id'
                AND data_type='character varying' AND character_maximum_length=36 AND is_nullable='YES') THEN
            RAISE EXCEPTION 'Missing/incorrect processor column on %; apply 2026_11_03_request_processors.sql', request_table;
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint c
                JOIN pg_attribute a ON a.attrelid=c.conrelid AND a.attname='processed_by_user_id'
                JOIN pg_attribute u ON u.attrelid=c.confrelid AND u.attname='id'
                WHERE c.conrelid=format('public.%I',request_table)::regclass
                AND c.conname='fk_' || short_name || '_processor_user' AND c.contype='f' AND c.convalidated
                AND c.confrelid='public.users'::regclass AND c.conkey=ARRAY[a.attnum] AND c.confkey=ARRAY[u.attnum]
                AND c.confdeltype IN ('a','r')) THEN
            RAISE EXCEPTION 'Missing/incorrect processor FK on %', request_table;
        END IF;
        EXECUTE format('SELECT count(*) FROM public.%I r LEFT JOIN public.users u ON u.id=r.processed_by_user_id WHERE r.processed_by_user_id IS NOT NULL AND u.id IS NULL', request_table) INTO mismatches;
        IF mismatches <> 0 THEN RAISE EXCEPTION 'Orphan processor identities on %', request_table; END IF;
    END LOOP;
END
$validation$;
SELECT 'registrations' AS request_type, count(*) AS total,
    count(processed_by_user_id) AS linked, count(*) FILTER (WHERE processed_by IS NOT NULL AND processed_by_user_id IS NULL) AS legacy_or_automated
    FROM registrations
UNION ALL SELECT 'room_transfer_requests',count(*),count(processed_by_user_id),count(*) FILTER (WHERE processed_by IS NOT NULL AND processed_by_user_id IS NULL) FROM room_transfer_requests
UNION ALL SELECT 'room_checkout_requests',count(*),count(processed_by_user_id),count(*) FILTER (WHERE processed_by IS NOT NULL AND processed_by_user_id IS NULL) FROM room_checkout_requests
UNION ALL SELECT 'support_maintenance_requests',count(*),count(processed_by_user_id),count(*) FILTER (WHERE processed_by IS NOT NULL AND processed_by_user_id IS NULL) FROM support_maintenance_requests;
ROLLBACK;
