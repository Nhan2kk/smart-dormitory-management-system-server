-- @statement-separator: EOF
-- No destructive DDL at startup: refuse the retired compatibility schema instead.
DO $clean_schema$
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
        RAISE EXCEPTION 'Legacy relationship columns remain. Stop the backend and run the explicit clean reset/default seed procedure before deploying this version.';
    END IF;
END
$clean_schema$;
