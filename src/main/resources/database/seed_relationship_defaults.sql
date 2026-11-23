-- Stable FK target for the existing DEFAULT utility-policy snapshot.
-- This is an internal snapshot, not a manager-created schedule; automatic issuing stays disabled.
-- Matches RoomUtilityPolicy.DEFAULT: close on the 1st, pay by the 10th, 0 late days, remind 3 days before.
-- Idempotent: never overwrite an existing configuration or operational data.
INSERT INTO room_utility_schedule (
    id, close_day, due_day, late_days, reminder_days, automatic_issue, effective_from,
    created_by, created_at
) VALUES (
    'DEFAULT', 1, 10, 0, 3, FALSE, '1970-01-01T00:00:00Z', NULL, NULL
) ON CONFLICT DO NOTHING;
