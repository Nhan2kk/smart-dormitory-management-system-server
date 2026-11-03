-- Entity relationship simplification: repeatable release guard, NO schema/data migration.
-- Existing columns, NOT NULL and foreign keys are intentionally retained for rollback.
-- Run with psql -v ON_ERROR_STOP=1 -f scripts/entity-relation-release-check.sql
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout = '15s';
DO $validation$
DECLARE mismatches bigint;
BEGIN
    -- Room.building
    SELECT audit.count INTO mismatches FROM (select count(*) from rooms r left join floors f on f.id=r.floor_id where f.id is null or r.building_id is distinct from f.building_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: Room.building (% mismatches)', mismatches;
    END IF;
    -- room_utility_report.room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_utility_report r left join room_utility_bill b on b.id=r.bill_id where b.id is null or r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_utility_report.room (% mismatches)', mismatches;
    END IF;
    -- room_utility_violation.room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_utility_violation r left join room_utility_bill b on b.id=r.bill_id where b.id is null or r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_utility_violation.room (% mismatches)', mismatches;
    END IF;
    -- room_utility_discipline_proposal.room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_utility_discipline_proposal r left join room_utility_bill b on b.id=r.bill_id where b.id is null or r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_utility_discipline_proposal.room (% mismatches)', mismatches;
    END IF;
    -- registrations.room
    SELECT audit.count INTO mismatches FROM (select count(*) from registrations r left join beds b on b.id=r.bed_id where r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: registrations.room (% mismatches)', mismatches;
    END IF;
    -- registrations.snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from registrations r left join buildings b on b.id=r.building_id left join floors f on f.id=r.floor_id where (r.building_id is not null and b.id is null) or (r.floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: registrations.snapshot (% mismatches)', mismatches;
    END IF;
    -- check_in_records.room
    SELECT audit.count INTO mismatches FROM (select count(*) from check_in_records r left join beds b on b.id=r.bed_id where r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: check_in_records.room (% mismatches)', mismatches;
    END IF;
    -- room_checkout_requests.room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_checkout_requests r left join beds b on b.id=r.bed_id where r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_checkout_requests.room (% mismatches)', mismatches;
    END IF;
    -- room_checkout_requests.snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from room_checkout_requests r left join buildings b on b.id=r.building_id left join floors f on f.id=r.floor_id where (r.building_id is not null and b.id is null) or (r.floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_checkout_requests.snapshot (% mismatches)', mismatches;
    END IF;
    -- room_transfer_requests.current_room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_transfer_requests r left join beds b on b.id=r.current_bed_id where r.current_room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_transfer_requests.current_room (% mismatches)', mismatches;
    END IF;
    -- room_transfer_requests.current_snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from room_transfer_requests r left join buildings b on b.id=r.current_building_id left join floors f on f.id=r.current_floor_id where (r.current_building_id is not null and b.id is null) or (r.current_floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_transfer_requests.current_snapshot (% mismatches)', mismatches;
    END IF;
    -- room_transfer_requests.desired_room
    SELECT audit.count INTO mismatches FROM (select count(*) from room_transfer_requests r left join beds b on b.id=r.desired_bed_id where r.desired_room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_transfer_requests.desired_room (% mismatches)', mismatches;
    END IF;
    -- room_transfer_requests.desired_snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from room_transfer_requests r left join buildings b on b.id=r.desired_building_id left join floors f on f.id=r.desired_floor_id where (r.desired_building_id is not null and b.id is null) or (r.desired_floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: room_transfer_requests.desired_snapshot (% mismatches)', mismatches;
    END IF;
    -- residency_records.room
    SELECT audit.count INTO mismatches FROM (select count(*) from residency_records r left join beds b on b.id=r.bed_id where r.room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: residency_records.room (% mismatches)', mismatches;
    END IF;
    -- residency_records.snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from residency_records r left join buildings b on b.id=r.building_id left join floors f on f.id=r.floor_id where (r.building_id is not null and b.id is null) or (r.floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: residency_records.snapshot (% mismatches)', mismatches;
    END IF;
    -- residency_records.old_room
    SELECT audit.count INTO mismatches FROM (select count(*) from residency_records r left join beds b on b.id=r.old_bed_id where r.old_room_id is distinct from b.room_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: residency_records.old_room (% mismatches)', mismatches;
    END IF;
    -- residency_records.old_snapshot
    SELECT audit.count INTO mismatches FROM (select count(*) from residency_records r left join buildings b on b.id=r.old_building_id left join floors f on f.id=r.old_floor_id where (r.old_building_id is not null and b.id is null) or (r.old_floor_id is not null and f.id is null)) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: residency_records.old_snapshot (% mismatches)', mismatches;
    END IF;
    -- CheckInRecord.student
    SELECT audit.count INTO mismatches FROM (select count(*) from check_in_records c left join registrations r on r.id=c.registration_id where r.id is null or c.student_id is distinct from r.student_id) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: CheckInRecord.student (% mismatches)', mismatches;
    END IF;
    -- all 24 existing columns
    SELECT audit.count INTO mismatches FROM (select count(*) from (values
            ('rooms','building_id','NO'),
            ('room_utility_report','room_id','NO'),
            ('room_utility_violation','room_id','NO'),
            ('room_utility_discipline_proposal','room_id','NO'),
            ('registrations','room_id','NO'),
            ('registrations','building_id','NO'),
            ('registrations','floor_id','NO'),
            ('check_in_records','room_id','NO'),
            ('check_in_records','student_id','NO'),
            ('room_checkout_requests','room_id','NO'),
            ('room_checkout_requests','building_id','NO'),
            ('room_checkout_requests','floor_id','YES'),
            ('room_transfer_requests','current_room_id','YES'),
            ('room_transfer_requests','current_building_id','YES'),
            ('room_transfer_requests','current_floor_id','YES'),
            ('room_transfer_requests','desired_room_id','NO'),
            ('room_transfer_requests','desired_building_id','NO'),
            ('room_transfer_requests','desired_floor_id','YES'),
            ('residency_records','room_id','YES'),
            ('residency_records','building_id','YES'),
            ('residency_records','floor_id','YES'),
            ('residency_records','old_room_id','YES'),
            ('residency_records','old_building_id','YES'),
            ('residency_records','old_floor_id','YES')) expected(table_name,column_name,nullable)
        left join information_schema.columns c on c.table_schema='public'
            and c.table_name=expected.table_name and c.column_name=expected.column_name
        where c.column_name is null or c.data_type <> 'character varying'
            or c.character_maximum_length <> 36 or c.is_nullable <> expected.nullable) audit;
    IF mismatches <> 0 THEN
        RAISE EXCEPTION 'Entity relationship preflight failed: all 24 existing columns (% mismatches)', mismatches;
    END IF;
    RAISE NOTICE 'Entity relationship release guard passed; no columns, constraints or data were changed';
END
$validation$;
ROLLBACK;

-- Stable processor identities are an additive follow-up to the 24 relationship removals.
\ir request-processor-audit.sql
