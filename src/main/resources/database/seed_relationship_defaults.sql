-- Stable FK target for the existing DEFAULT utility-policy snapshot.
-- This is an internal snapshot, not a manager-created schedule; automatic issuing stays disabled.
-- Matches RoomUtilityPolicy.DEFAULT: deadline 9 days after closing (end of the 10th), no separate minimum.
-- Idempotent: never overwrite an existing configuration or operational data.
INSERT INTO room_utility_schedule (
    id, close_day, close_hour, payment_days, due_hour, due_minute, due_day_of_month,
    min_payment_days, due_soon_warning_hours, daily_reminder_hour, grace_period_days,
    final_warning_hours_before_grace_end, suspension_enabled, discipline_overdue_days,
    discipline_violation_count, discipline_window_months, automatic_issue, effective_from,
    created_by, created_at
) VALUES (
    'DEFAULT', 1, 0, 9, 23, 59, NULL, NULL, 72, 8, 5, 48, TRUE, 30, 3, 12,
    FALSE, '1970-01-01T00:00:00Z', NULL, NULL
) ON CONFLICT DO NOTHING;
