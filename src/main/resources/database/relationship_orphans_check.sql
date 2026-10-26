-- Read-only inventory of all 148 foreign keys in the connected relational model.
-- Run after migrate-connect-all-tables.sql; legacy schemas do not yet contain the new reference columns.
-- This script never modifies data. SYSTEM/username audit snapshots and IoT business device IDs are not foreign keys.

SELECT 'assets.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM assets s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'assets.floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.floor_id AS text) AS referenced_id
FROM assets s LEFT JOIN floors t ON t.id = s.floor_id
WHERE s.floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'assets.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM assets s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'asset_maintenance_records.asset_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.asset_id AS text) AS referenced_id
FROM asset_maintenance_records s LEFT JOIN assets t ON t.id = s.asset_id
WHERE s.asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'attachments.uploaded_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.uploaded_by AS text) AS referenced_id
FROM attachments s LEFT JOIN users t ON t.id = s.uploaded_by
WHERE s.uploaded_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'beds.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM beds s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'beds.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM beds s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'bills.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM bills s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'bill_payment_attempts.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM bill_payment_attempts s LEFT JOIN bills t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'bill_payment_attempts.sepay_transaction_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM bill_payment_attempts s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'campaign_reminder_configurations.updated_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.updated_by AS text) AS referenced_id
FROM campaign_reminder_configurations s LEFT JOIN users t ON t.id = s.updated_by
WHERE s.updated_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'campaign_reminder_milestones.configuration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.configuration_id AS text) AS referenced_id
FROM campaign_reminder_milestones s LEFT JOIN campaign_reminder_configurations t ON t.id = s.configuration_id
WHERE s.configuration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'campaign_term_reminders.campaign_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM campaign_term_reminders s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'chat_ai_configurations.updated_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.updated_by AS text) AS referenced_id
FROM chat_ai_configurations s LEFT JOIN users t ON t.id = s.updated_by
WHERE s.updated_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'chat_ai_data_sources.configuration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.configuration_id AS text) AS referenced_id
FROM chat_ai_data_sources s LEFT JOIN chat_ai_configurations t ON t.id = s.configuration_id
WHERE s.configuration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'chat_ai_quick_questions.configuration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.configuration_id AS text) AS referenced_id
FROM chat_ai_quick_questions s LEFT JOIN chat_ai_configurations t ON t.id = s.configuration_id
WHERE s.configuration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_asset_evaluations.asset_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.asset_id AS text) AS referenced_id
FROM check_in_asset_evaluations s LEFT JOIN assets t ON t.id = s.asset_id
WHERE s.asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_asset_evaluations.check_in_record_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.check_in_record_id AS text) AS referenced_id
FROM check_in_asset_evaluations s LEFT JOIN check_in_records t ON t.id = s.check_in_record_id
WHERE s.check_in_record_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_asset_evaluation_evidence.evaluation_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.evaluation_id AS text) AS referenced_id
FROM check_in_asset_evaluation_evidence s LEFT JOIN check_in_asset_evaluations t ON t.id = s.evaluation_id
WHERE s.evaluation_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bed_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN beds t ON t.id = s.bed_id
WHERE s.bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.registration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.room_transfer_request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_transfer_request_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN room_transfer_requests t ON t.id = s.room_transfer_request_id
WHERE s.room_transfer_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'employees.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM employees s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'floors.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM floors s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_devices.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM iot_devices s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.acknowledged_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.acknowledged_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.acknowledged_by
WHERE s.acknowledged_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.resolved_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.resolved_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.resolved_by
WHERE s.resolved_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.verdict_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.verdict_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.verdict_by
WHERE s.verdict_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'password_reset_requests.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM password_reset_requests s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'refresh_tokens.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM refresh_tokens s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'refund_log.refunded_by_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.refunded_by_id AS text) AS referenced_id
FROM refund_log s LEFT JOIN users t ON t.id = s.refunded_by_id
WHERE s.refunded_by_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'refund_log.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM refund_log s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'registrations.bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bed_id AS text) AS referenced_id
FROM registrations s LEFT JOIN beds t ON t.id = s.bed_id
WHERE s.bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM registrations s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.campaign_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM registrations s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.floor_id AS text) AS referenced_id
FROM registrations s LEFT JOIN floors t ON t.id = s.floor_id
WHERE s.floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM registrations s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM registrations s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'registration_campaign_audiences.campaign_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM registration_campaign_audiences s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_campaign_buildings.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM registration_campaign_buildings s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_campaign_buildings.campaign_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM registration_campaign_buildings s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_campaign_building_quotas.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM registration_campaign_building_quotas s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_campaign_building_quotas.campaign_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM registration_campaign_building_quotas s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_payment_attempts.registration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM registration_payment_attempts s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_payment_attempts.sepay_transaction_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM registration_payment_attempts s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'regulation_documents.category_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.category_id AS text) AS referenced_id
FROM regulation_documents s LEFT JOIN regulation_categories t ON t.id = s.category_id
WHERE s.category_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'regulation_documents.created_by_user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.created_by_user_id AS text) AS referenced_id
FROM regulation_documents s LEFT JOIN users t ON t.id = s.created_by_user_id
WHERE s.created_by_user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bed_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN beds t ON t.id = s.bed_id
WHERE s.bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.floor_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN floors t ON t.id = s.floor_id
WHERE s.floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.old_bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.old_bed_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN beds t ON t.id = s.old_bed_id
WHERE s.old_bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.old_building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.old_building_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN buildings t ON t.id = s.old_building_id
WHERE s.old_building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.old_floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.old_floor_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN floors t ON t.id = s.old_floor_id
WHERE s.old_floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.old_room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.old_room_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN rooms t ON t.id = s.old_room_id
WHERE s.old_room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.registration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.room_checkout_request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_checkout_request_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN room_checkout_requests t ON t.id = s.room_checkout_request_id
WHERE s.room_checkout_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.room_transfer_request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_transfer_request_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN room_transfer_requests t ON t.id = s.room_transfer_request_id
WHERE s.room_transfer_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'role_permissions.configuration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.configuration_id AS text) AS referenced_id
FROM role_permissions s LEFT JOIN permission_configurations t ON t.id = s.configuration_id
WHERE s.configuration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'role_permissions.granted_by_user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.granted_by_user_id AS text) AS referenced_id
FROM role_permissions s LEFT JOIN users t ON t.id = s.granted_by_user_id
WHERE s.granted_by_user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'rooms.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM rooms s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'rooms.floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.floor_id AS text) AS referenced_id
FROM rooms s LEFT JOIN floors t ON t.id = s.floor_id
WHERE s.floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_asset_evaluations.asset_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.asset_id AS text) AS referenced_id
FROM room_checkout_asset_evaluations s LEFT JOIN assets t ON t.id = s.asset_id
WHERE s.asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_asset_evaluations.room_checkout_request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_checkout_request_id AS text) AS referenced_id
FROM room_checkout_asset_evaluations s LEFT JOIN room_checkout_requests t ON t.id = s.room_checkout_request_id
WHERE s.room_checkout_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_asset_evaluation_evidence.evaluation_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.evaluation_id AS text) AS referenced_id
FROM room_checkout_asset_evaluation_evidence s LEFT JOIN room_checkout_asset_evaluations t ON t.id = s.evaluation_id
WHERE s.evaluation_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bed_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN beds t ON t.id = s.bed_id
WHERE s.bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.floor_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN floors t ON t.id = s.floor_id
WHERE s.floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_checkout_request_attachments.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM room_checkout_request_attachments s LEFT JOIN room_checkout_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_request_refund_proofs.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM room_checkout_request_refund_proofs s LEFT JOIN room_checkout_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_asset_evaluations.asset_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.asset_id AS text) AS referenced_id
FROM room_transfer_asset_evaluations s LEFT JOIN assets t ON t.id = s.asset_id
WHERE s.asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_asset_evaluations.room_transfer_request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_transfer_request_id AS text) AS referenced_id
FROM room_transfer_asset_evaluations s LEFT JOIN room_transfer_requests t ON t.id = s.room_transfer_request_id
WHERE s.room_transfer_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_asset_evaluation_evidence.evaluation_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.evaluation_id AS text) AS referenced_id
FROM room_transfer_asset_evaluation_evidence s LEFT JOIN room_transfer_asset_evaluations t ON t.id = s.evaluation_id
WHERE s.evaluation_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.current_bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.current_bed_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN beds t ON t.id = s.current_bed_id
WHERE s.current_bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.current_building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.current_building_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN buildings t ON t.id = s.current_building_id
WHERE s.current_building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.current_floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.current_floor_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN floors t ON t.id = s.current_floor_id
WHERE s.current_floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.current_room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.current_room_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN rooms t ON t.id = s.current_room_id
WHERE s.current_room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.desired_bed_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.desired_bed_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN beds t ON t.id = s.desired_bed_id
WHERE s.desired_bed_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.desired_building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.desired_building_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN buildings t ON t.id = s.desired_building_id
WHERE s.desired_building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.desired_floor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.desired_floor_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN floors t ON t.id = s.desired_floor_id
WHERE s.desired_floor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.desired_room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.desired_room_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN rooms t ON t.id = s.desired_room_id
WHERE s.desired_room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.origin_check_in_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.origin_check_in_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN check_in_records t ON t.id = s.origin_check_in_id
WHERE s.origin_check_in_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_transfer_request_attachments.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM room_transfer_request_attachments s LEFT JOIN room_transfer_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_request_refund_proofs.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM room_transfer_request_refund_proofs s LEFT JOIN room_transfer_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.debt_confirmed_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.debt_confirmed_by AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN users t ON t.id = s.debt_confirmed_by
WHERE s.debt_confirmed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.proposed_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.proposed_by AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN users t ON t.id = s.proposed_by
WHERE s.proposed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.proposed_representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.proposed_representative_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN students t ON t.user_id = s.proposed_representative_id
WHERE s.proposed_representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_account.representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_account.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.cash_collected_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.cash_collected_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN users t ON t.id = s.cash_collected_by
WHERE s.cash_collected_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.paid_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.paid_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN students t ON t.user_id = s.paid_by
WHERE s.paid_by IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_bill.representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_bill.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.schedule_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.schedule_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN room_utility_schedule t ON t.id = s.schedule_id
WHERE s.schedule_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.sepay_transaction_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.service_action_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.service_action_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN users t ON t.id = s.service_action_by
WHERE s.service_action_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.handled_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.handled_by AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN users t ON t.id = s.handled_by
WHERE s.handled_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_handover.actor_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.actor_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN users t ON t.id = s.actor_id
WHERE s.actor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_handover.previous_representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.previous_representative_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN students t ON t.user_id = s.previous_representative_id
WHERE s.previous_representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_handover.representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_handover.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_notification.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_notification s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.transaction_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.transaction_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN sepay_transactions t ON t.id = s.transaction_id
WHERE s.transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.accused_student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.accused_student_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN students t ON t.user_id = s.accused_student_id
WHERE s.accused_student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_report.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.reporter_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.reporter_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN students t ON t.user_id = s.reporter_id
WHERE s.reporter_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_report.representative_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_report.reviewed_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.reviewed_by AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN users t ON t.id = s.reviewed_by
WHERE s.reviewed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_schedule.created_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.created_by AS text) AS referenced_id
FROM room_utility_schedule s LEFT JOIN users t ON t.id = s.created_by
WHERE s.created_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.report_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.report_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN room_utility_report t ON t.id = s.report_id
WHERE s.report_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.revoked_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.revoked_by AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN users t ON t.id = s.revoked_by
WHERE s.revoked_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'sepay_transactions.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN bills t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'sepay_transactions.registration_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'sepay_transactions.room_utility_bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_utility_bill_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN room_utility_bill t ON t.id = s.room_utility_bill_id
WHERE s.room_utility_bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'students.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM students s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'student_emergency_contacts.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM student_emergency_contacts s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'support_maintenance_feedback_attachments.feedback_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.feedback_id AS text) AS referenced_id
FROM support_maintenance_feedback_attachments s LEFT JOIN support_maintenance_feedback_history t ON t.id = s.feedback_id
WHERE s.feedback_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_feedback_history.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM support_maintenance_feedback_history s LEFT JOIN support_maintenance_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.bill_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN bills t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.building_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.building_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN buildings t ON t.id = s.building_id
WHERE s.building_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.origin_check_in_asset_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.origin_check_in_asset_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN assets t ON t.id = s.origin_check_in_asset_id
WHERE s.origin_check_in_asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.room_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.student_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'support_maintenance_request_attachments.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM support_maintenance_request_attachments s LEFT JOIN support_maintenance_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_request_feedback_attachments.request_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.request_id AS text) AS referenced_id
FROM support_maintenance_request_feedback_attachments s LEFT JOIN support_maintenance_requests t ON t.id = s.request_id
WHERE s.request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permissions.granted_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.granted_by AS text) AS referenced_id
FROM user_permissions s LEFT JOIN users t ON t.id = s.granted_by
WHERE s.granted_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permissions.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM user_permissions s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permission_configurations.configured_by' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.configured_by AS text) AS referenced_id
FROM user_permission_configurations s LEFT JOIN users t ON t.id = s.configured_by
WHERE s.configured_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permission_configurations.user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM user_permission_configurations s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'utility_tariff_tier.tariff_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.tariff_id AS text) AS referenced_id
FROM utility_tariff_tier s LEFT JOIN utility_tariff_version t ON t.id = s.tariff_id
WHERE s.tariff_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'utility_tariff_version.activated_by_user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.activated_by_user_id AS text) AS referenced_id
FROM utility_tariff_version s LEFT JOIN users t ON t.id = s.activated_by_user_id
WHERE s.activated_by_user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'utility_tariff_version.created_by_user_id' AS relationship, COALESCE(to_jsonb(s)->>'id', to_jsonb(s)->>'user_id', to_jsonb(s)->>'room_id', s.ctid::text) AS source_id, CAST(s.created_by_user_id AS text) AS referenced_id
FROM utility_tariff_version s LEFT JOIN users t ON t.id = s.created_by_user_id
WHERE s.created_by_user_id IS NOT NULL AND t.id IS NULL;
