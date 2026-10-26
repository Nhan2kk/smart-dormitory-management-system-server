-- Chuyển DB đang có sang mô hình "mọi bảng đều có quan hệ khóa ngoại" (docs/PLAN_ENTITY_RELATIONSHIP_MAPPING.md, mục 16).
-- Chuẩn bị cột/dữ liệu và tạo đủ FK trong cùng transaction; sau đó khởi động bằng JPA_DDL_AUTO=validate.
-- Chạy được nhiều lần. Một transaction: lỗi ở bất kỳ bước nào thì không thay đổi gì.
-- Bắt buộc: backup trước và dừng backend khi chạy.

BEGIN;

CREATE TEMP TABLE sdms_relationship_migration (
    source_table text, source_column text, target_table text, target_column text
) ON COMMIT DROP;
INSERT INTO sdms_relationship_migration VALUES
        ('assets', 'building_id', 'buildings', 'id'),
        ('assets', 'floor_id', 'floors', 'id'),
        ('assets', 'room_id', 'rooms', 'id'),
        ('asset_maintenance_records', 'asset_id', 'assets', 'id'),
        ('attachments', 'uploaded_by', 'users', 'id'),
        ('beds', 'room_id', 'rooms', 'id'),
        ('beds', 'student_id', 'students', 'user_id'),
        ('bills', 'student_id', 'students', 'user_id'),
        ('bill_payment_attempts', 'bill_id', 'bills', 'id'),
        ('bill_payment_attempts', 'sepay_transaction_id', 'sepay_transactions', 'id'),
        ('campaign_reminder_configurations', 'updated_by', 'users', 'id'),
        ('campaign_reminder_milestones', 'configuration_id', 'campaign_reminder_configurations', 'id'),
        ('campaign_term_reminders', 'campaign_id', 'registration_campaigns', 'id'),
        ('chat_ai_configurations', 'updated_by', 'users', 'id'),
        ('chat_ai_data_sources', 'configuration_id', 'chat_ai_configurations', 'id'),
        ('chat_ai_quick_questions', 'configuration_id', 'chat_ai_configurations', 'id'),
        ('check_in_asset_evaluations', 'asset_id', 'assets', 'id'),
        ('check_in_asset_evaluations', 'check_in_record_id', 'check_in_records', 'id'),
        ('check_in_asset_evaluation_evidence', 'evaluation_id', 'check_in_asset_evaluations', 'id'),
        ('check_in_records', 'bed_id', 'beds', 'id'),
        ('check_in_records', 'registration_id', 'registrations', 'id'),
        ('check_in_records', 'room_id', 'rooms', 'id'),
        ('check_in_records', 'room_transfer_request_id', 'room_transfer_requests', 'id'),
        ('check_in_records', 'student_id', 'students', 'user_id'),
        ('employees', 'user_id', 'users', 'id'),
        ('floors', 'building_id', 'buildings', 'id'),
        ('iot_devices', 'room_id', 'rooms', 'id'),
        ('iot_incidents', 'acknowledged_by', 'users', 'id'),
        ('iot_incidents', 'resolved_by', 'users', 'id'),
        ('iot_incidents', 'room_id', 'rooms', 'id'),
        ('iot_incidents', 'verdict_by', 'users', 'id'),
        ('password_reset_requests', 'user_id', 'users', 'id'),
        ('refresh_tokens', 'user_id', 'users', 'id'),
        ('refund_log', 'refunded_by_id', 'users', 'id'),
        ('refund_log', 'student_id', 'students', 'user_id'),
        ('registrations', 'bed_id', 'beds', 'id'),
        ('registrations', 'building_id', 'buildings', 'id'),
        ('registrations', 'campaign_id', 'registration_campaigns', 'id'),
        ('registrations', 'floor_id', 'floors', 'id'),
        ('registrations', 'room_id', 'rooms', 'id'),
        ('registrations', 'student_id', 'students', 'user_id'),
        ('registration_campaign_audiences', 'campaign_id', 'registration_campaigns', 'id'),
        ('registration_campaign_buildings', 'building_id', 'buildings', 'id'),
        ('registration_campaign_buildings', 'campaign_id', 'registration_campaigns', 'id'),
        ('registration_campaign_building_quotas', 'building_id', 'buildings', 'id'),
        ('registration_campaign_building_quotas', 'campaign_id', 'registration_campaigns', 'id'),
        ('registration_payment_attempts', 'registration_id', 'registrations', 'id'),
        ('registration_payment_attempts', 'sepay_transaction_id', 'sepay_transactions', 'id'),
        ('regulation_documents', 'category_id', 'regulation_categories', 'id'),
        ('regulation_documents', 'created_by_user_id', 'users', 'id'),
        ('residency_records', 'bed_id', 'beds', 'id'),
        ('residency_records', 'building_id', 'buildings', 'id'),
        ('residency_records', 'floor_id', 'floors', 'id'),
        ('residency_records', 'old_bed_id', 'beds', 'id'),
        ('residency_records', 'old_building_id', 'buildings', 'id'),
        ('residency_records', 'old_floor_id', 'floors', 'id'),
        ('residency_records', 'old_room_id', 'rooms', 'id'),
        ('residency_records', 'registration_id', 'registrations', 'id'),
        ('residency_records', 'room_checkout_request_id', 'room_checkout_requests', 'id'),
        ('residency_records', 'room_id', 'rooms', 'id'),
        ('residency_records', 'room_transfer_request_id', 'room_transfer_requests', 'id'),
        ('residency_records', 'student_id', 'students', 'user_id'),
        ('role_permissions', 'configuration_id', 'permission_configurations', 'id'),
        ('role_permissions', 'granted_by_user_id', 'users', 'id'),
        ('rooms', 'building_id', 'buildings', 'id'),
        ('rooms', 'floor_id', 'floors', 'id'),
        ('room_checkout_asset_evaluations', 'asset_id', 'assets', 'id'),
        ('room_checkout_asset_evaluations', 'room_checkout_request_id', 'room_checkout_requests', 'id'),
        ('room_checkout_asset_evaluation_evidence', 'evaluation_id', 'room_checkout_asset_evaluations', 'id'),
        ('room_checkout_requests', 'bed_id', 'beds', 'id'),
        ('room_checkout_requests', 'building_id', 'buildings', 'id'),
        ('room_checkout_requests', 'floor_id', 'floors', 'id'),
        ('room_checkout_requests', 'room_id', 'rooms', 'id'),
        ('room_checkout_requests', 'student_id', 'students', 'user_id'),
        ('room_checkout_request_attachments', 'request_id', 'room_checkout_requests', 'id'),
        ('room_checkout_request_refund_proofs', 'request_id', 'room_checkout_requests', 'id'),
        ('room_transfer_asset_evaluations', 'asset_id', 'assets', 'id'),
        ('room_transfer_asset_evaluations', 'room_transfer_request_id', 'room_transfer_requests', 'id'),
        ('room_transfer_asset_evaluation_evidence', 'evaluation_id', 'room_transfer_asset_evaluations', 'id'),
        ('room_transfer_requests', 'current_bed_id', 'beds', 'id'),
        ('room_transfer_requests', 'current_building_id', 'buildings', 'id'),
        ('room_transfer_requests', 'current_floor_id', 'floors', 'id'),
        ('room_transfer_requests', 'current_room_id', 'rooms', 'id'),
        ('room_transfer_requests', 'desired_bed_id', 'beds', 'id'),
        ('room_transfer_requests', 'desired_building_id', 'buildings', 'id'),
        ('room_transfer_requests', 'desired_floor_id', 'floors', 'id'),
        ('room_transfer_requests', 'desired_room_id', 'rooms', 'id'),
        ('room_transfer_requests', 'origin_check_in_id', 'check_in_records', 'id'),
        ('room_transfer_requests', 'student_id', 'students', 'user_id'),
        ('room_transfer_request_attachments', 'request_id', 'room_transfer_requests', 'id'),
        ('room_transfer_request_refund_proofs', 'request_id', 'room_transfer_requests', 'id'),
        ('room_utility_account', 'debt_confirmed_by', 'users', 'id'),
        ('room_utility_account', 'proposed_by', 'users', 'id'),
        ('room_utility_account', 'proposed_representative_id', 'students', 'user_id'),
        ('room_utility_account', 'representative_id', 'students', 'user_id'),
        ('room_utility_account', 'room_id', 'rooms', 'id'),
        ('room_utility_bill', 'cash_collected_by', 'users', 'id'),
        ('room_utility_bill', 'paid_by', 'students', 'user_id'),
        ('room_utility_bill', 'representative_id', 'students', 'user_id'),
        ('room_utility_bill', 'room_id', 'rooms', 'id'),
        ('room_utility_bill', 'schedule_id', 'room_utility_schedule', 'id'),
        ('room_utility_bill', 'sepay_transaction_id', 'sepay_transactions', 'id'),
        ('room_utility_bill', 'service_action_by', 'users', 'id'),
        ('room_utility_discipline_proposal', 'bill_id', 'room_utility_bill', 'id'),
        ('room_utility_discipline_proposal', 'handled_by', 'users', 'id'),
        ('room_utility_discipline_proposal', 'room_id', 'rooms', 'id'),
        ('room_utility_discipline_proposal', 'student_id', 'students', 'user_id'),
        ('room_utility_handover', 'actor_id', 'users', 'id'),
        ('room_utility_handover', 'previous_representative_id', 'students', 'user_id'),
        ('room_utility_handover', 'representative_id', 'students', 'user_id'),
        ('room_utility_handover', 'room_id', 'rooms', 'id'),
        ('room_utility_notification', 'bill_id', 'room_utility_bill', 'id'),
        ('room_utility_payment_attempt', 'bill_id', 'room_utility_bill', 'id'),
        ('room_utility_payment_attempt', 'student_id', 'students', 'user_id'),
        ('room_utility_payment_attempt', 'transaction_id', 'sepay_transactions', 'id'),
        ('room_utility_report', 'accused_student_id', 'students', 'user_id'),
        ('room_utility_report', 'bill_id', 'room_utility_bill', 'id'),
        ('room_utility_report', 'reporter_id', 'students', 'user_id'),
        ('room_utility_report', 'representative_id', 'students', 'user_id'),
        ('room_utility_report', 'reviewed_by', 'users', 'id'),
        ('room_utility_report', 'room_id', 'rooms', 'id'),
        ('room_utility_schedule', 'created_by', 'users', 'id'),
        ('room_utility_violation', 'bill_id', 'room_utility_bill', 'id'),
        ('room_utility_violation', 'report_id', 'room_utility_report', 'id'),
        ('room_utility_violation', 'revoked_by', 'users', 'id'),
        ('room_utility_violation', 'room_id', 'rooms', 'id'),
        ('room_utility_violation', 'student_id', 'students', 'user_id'),
        ('sepay_transactions', 'bill_id', 'bills', 'id'),
        ('sepay_transactions', 'registration_id', 'registrations', 'id'),
        ('sepay_transactions', 'room_utility_bill_id', 'room_utility_bill', 'id'),
        ('students', 'user_id', 'users', 'id'),
        ('student_emergency_contacts', 'student_id', 'students', 'user_id'),
        ('support_maintenance_feedback_attachments', 'feedback_id', 'support_maintenance_feedback_history', 'id'),
        ('support_maintenance_feedback_history', 'request_id', 'support_maintenance_requests', 'id'),
        ('support_maintenance_requests', 'bill_id', 'bills', 'id'),
        ('support_maintenance_requests', 'building_id', 'buildings', 'id'),
        ('support_maintenance_requests', 'origin_check_in_asset_id', 'assets', 'id'),
        ('support_maintenance_requests', 'room_id', 'rooms', 'id'),
        ('support_maintenance_requests', 'student_id', 'students', 'user_id'),
        ('support_maintenance_request_attachments', 'request_id', 'support_maintenance_requests', 'id'),
        ('support_maintenance_request_feedback_attachments', 'request_id', 'support_maintenance_requests', 'id'),
        ('user_permissions', 'granted_by', 'users', 'id'),
        ('user_permissions', 'user_id', 'users', 'id'),
        ('user_permission_configurations', 'configured_by', 'users', 'id'),
        ('user_permission_configurations', 'user_id', 'users', 'id'),
        ('utility_tariff_tier', 'tariff_id', 'utility_tariff_version', 'id'),
        ('utility_tariff_version', 'activated_by_user_id', 'users', 'id'),
        ('utility_tariff_version', 'created_by_user_id', 'users', 'id');


-- 1. Add real references while retaining original audit labels/IDs for history and API compatibility.
ALTER TABLE role_permissions ADD COLUMN IF NOT EXISTS granted_by_user_id varchar(36);
ALTER TABLE role_permissions ADD COLUMN IF NOT EXISTS configuration_id varchar(50);
ALTER TABLE room_utility_report ALTER COLUMN representative_id DROP NOT NULL;
ALTER TABLE chat_ai_configurations ADD COLUMN IF NOT EXISTS updated_by varchar(36);
ALTER TABLE campaign_reminder_configurations ADD COLUMN IF NOT EXISTS updated_by varchar(36);
ALTER TABLE regulation_documents ADD COLUMN IF NOT EXISTS created_by_user_id varchar(36);
ALTER TABLE utility_tariff_version ADD COLUMN IF NOT EXISTS created_by_user_id varchar(36);
ALTER TABLE utility_tariff_version ADD COLUMN IF NOT EXISTS activated_by_user_id varchar(36);

-- 2. Resolve known actors. Unknown/deleted accounts retain the exact original audit value.
UPDATE role_permissions p SET granted_by_user_id = u.id FROM users u
WHERE p.granted_by_user_id IS NULL AND p.granted_by = u.id;
UPDATE role_permissions p SET configuration_id = c.id
FROM permission_configurations c
WHERE p.configuration_id IS NULL
  AND c.id = CASE p.role WHEN 'EMPLOYEE' THEN 'RBAC_V1' WHEN 'STUDENT' THEN 'RBAC_STUDENT_V1' END;
UPDATE room_utility_report SET representative_id = NULL WHERE representative_id = '';
UPDATE regulation_documents d SET created_by_user_id = u.id FROM users u
WHERE d.created_by_user_id IS NULL AND u.id = COALESCE(
    (SELECT x.id FROM users x WHERE x.id = d.created_by),
    (SELECT x.id FROM users x WHERE x.username = d.created_by));
UPDATE utility_tariff_version t SET created_by_user_id = u.id FROM users u
WHERE t.created_by_user_id IS NULL AND u.id = COALESCE(
    (SELECT x.id FROM users x WHERE x.id = t.created_by),
    (SELECT x.id FROM users x WHERE x.username = t.created_by));
UPDATE utility_tariff_version t SET activated_by_user_id = u.id FROM users u
WHERE t.activated_by_user_id IS NULL AND u.id = COALESCE(
    (SELECT x.id FROM users x WHERE x.id = t.activated_by),
    (SELECT x.id FROM users x WHERE x.username = t.activated_by));

-- 2b. Preserve the established DEFAULT bill snapshot as a real FK target.
-- Stable FK target for the existing DEFAULT utility-policy snapshot.
-- This is an internal snapshot, not a manager-created schedule; automatic issuing stays disabled.
-- Idempotent: never overwrite an existing configuration or operational data.
INSERT INTO room_utility_schedule (
    id, close_day, close_hour, payment_days, due_hour, due_minute, due_day_of_month,
    min_payment_days, due_soon_warning_hours, daily_reminder_hour, grace_period_days,
    final_warning_hours_before_grace_end, suspension_enabled, discipline_overdue_days,
    discipline_violation_count, discipline_window_months, automatic_issue, effective_from,
    created_by, created_at
) VALUES (
    'DEFAULT', 1, 0, 10, 23, 59, 10, 3, 72, 8, 5, 48, TRUE, 30, 3, 12,
    FALSE, '1970-01-01T00:00:00Z', NULL, NULL
) ON CONFLICT DO NOTHING;

-- 3. Kiểm tra toàn bộ 148 khóa ngoại: còn giá trị trỏ tới bản ghi không tồn tại thì DỪNG và liệt kê,
--    Không tự xóa/sửa các bản ghi mồ côi. Xử lý theo nghiệp vụ rồi chạy lại script.
DO $$
DECLARE
    relation record;
    orphan_count bigint;
    problems text[] := ARRAY[]::text[];
BEGIN
    FOR relation IN
        SELECT * FROM sdms_relationship_migration
    LOOP
        IF to_regclass('public.' || relation.source_table) IS NULL
            OR to_regclass('public.' || relation.target_table) IS NULL THEN
            RAISE EXCEPTION 'Thiếu bảng cần migration: % hoặc %', relation.source_table, relation.target_table;
        END IF;
        EXECUTE format(
            'SELECT count(*) FROM public.%I s WHERE s.%I IS NOT NULL '
            || 'AND NOT EXISTS (SELECT 1 FROM public.%I t WHERE t.%I = s.%I)',
            relation.source_table, relation.source_column, relation.target_table, relation.target_column,
            relation.source_column) INTO orphan_count;
        IF orphan_count > 0 THEN
            problems := problems || format('%s.%s → %s: %s dòng', relation.source_table, relation.source_column,
                relation.target_table, orphan_count);
        END IF;
    END LOOP;
    IF cardinality(problems) > 0 THEN
        RAISE EXCEPTION 'Còn dữ liệu trỏ tới bản ghi không tồn tại, không thể bật khóa ngoại: %', problems;
    END IF;
    -- Add constraints only after every reference has passed the preflight check.
    -- The previous loop is reused below through a separate complete catalogue.
    RAISE NOTICE 'Đã kiểm tra % khóa ngoại: dữ liệu sẵn sàng.', 148;
END $$;


-- 4. Create every missing FK explicitly; do not depend on Hibernate update swallowing DDL errors.
DO $$
DECLARE
    relation record;
BEGIN
    FOR relation IN
        SELECT * FROM sdms_relationship_migration
    LOOP
        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint c
            JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1]
            JOIN pg_attribute b ON b.attrelid = c.confrelid AND b.attnum = c.confkey[1]
            WHERE c.contype = 'f' AND c.conrelid = to_regclass('public.' || relation.source_table)
              AND c.confrelid = to_regclass('public.' || relation.target_table)
              AND array_length(c.conkey, 1) = 1 AND a.attname = relation.source_column AND b.attname = relation.target_column
        ) THEN
            EXECUTE format('ALTER TABLE public.%I ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES public.%I (%I)',
                relation.source_table, 'fk_sdms_' || md5(relation.source_table || '.' || relation.source_column),
                relation.source_column, relation.target_table, relation.target_column);
        END IF;
    END LOOP;
END $$;

COMMIT;
