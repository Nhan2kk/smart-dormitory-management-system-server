-- Read-only audit for the clean schema. No DROP/ALTER/seed operations.
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout = '15s';
DO $validation$
DECLARE t text; p text; part text; fk text;
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns c JOIN (VALUES
        ('rooms','building_id'),
        ('room_utility_report','room_id'),
        ('room_utility_violation','room_id'),
        ('room_utility_discipline_proposal','room_id'),
        ('registrations','room_id'),
        ('check_in_records','room_id'),
        ('check_in_records','student_id'),
        ('room_checkout_requests','room_id'),
        ('room_transfer_requests','current_room_id'),
        ('room_transfer_requests','desired_room_id'),
        ('residency_records','room_id'),
        ('residency_records','old_room_id')
    ) retired(table_name,column_name) ON c.table_name=retired.table_name AND c.column_name=retired.column_name WHERE c.table_schema='public') THEN
        RAISE EXCEPTION 'Retired compatibility columns remain; clean reset required';
    END IF;
    FOR t,p IN SELECT * FROM (VALUES
        ('registrations',''),('room_checkout_requests',''),('room_transfer_requests','current_'),
        ('room_transfer_requests','desired_'),('residency_records',''),('residency_records','old_')
    ) locations(table_name,column_prefix) LOOP
        FOREACH part IN ARRAY ARRAY['building','floor'] LOOP
            fk := 'fk_' || replace(t,'room_','') || '_' || p || part || '_snapshot';
            IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=format('public.%I',t)::regclass AND conname=fk AND contype='f' AND convalidated AND confrelid=format('public.%I',part || 's')::regclass) THEN
                RAISE EXCEPTION 'Missing snapshot identity FK %',fk;
            END IF;
        END LOOP;
    END LOOP;
END
$validation$;
ROLLBACK;
\ir request-processor-audit.sql
