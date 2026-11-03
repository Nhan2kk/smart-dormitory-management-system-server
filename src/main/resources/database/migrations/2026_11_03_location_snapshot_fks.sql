-- @statement-separator: EOF
-- Snapshot identities remain protected even though they are embeddable scalar IDs.
BEGIN;
DO $snapshots$
DECLARE t text; p text; part text; fk text;
BEGIN
    FOR t,p IN SELECT * FROM (VALUES
        ('registrations',''),
        ('room_checkout_requests',''),
        ('room_transfer_requests','current_'),
        ('room_transfer_requests','desired_'),
        ('residency_records',''),
        ('residency_records','old_')
    ) locations(table_name,column_prefix)
    LOOP
        FOREACH part IN ARRAY ARRAY['building','floor'] LOOP
            fk := 'fk_' || replace(t,'room_','') || '_' || p || part || '_snapshot';
            IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=format('public.%I',t)::regclass AND conname=fk) THEN
                EXECUTE format('ALTER TABLE public.%I ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES public.%I(id) ON DELETE RESTRICT',t,fk,p || part || '_id',part || 's');
            END IF;
        END LOOP;
    END LOOP;
END
$snapshots$;
COMMIT;
