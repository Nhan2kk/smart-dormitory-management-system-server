-- Read-only inventory of the 68 relationships mapped in phase 1.
-- No cleanup or foreign keys are applied by this script.
-- RolePermission.grantedBy (SYSTEM), RoomUtilityReport.representativeId (blank sentinel),
-- and IotIncident.deviceId (business identifier) are deliberately excluded.

SELECT 'user_permissions.user_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM user_permissions s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permissions.granted_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.granted_by AS text) AS referenced_id
FROM user_permissions s LEFT JOIN users t ON t.id = s.granted_by
WHERE s.granted_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permission_configurations.user_id' AS relationship, CAST(s.user_id AS text) AS source_id, CAST(s.user_id AS text) AS referenced_id
FROM user_permission_configurations s LEFT JOIN users t ON t.id = s.user_id
WHERE s.user_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'user_permission_configurations.configured_by' AS relationship, CAST(s.user_id AS text) AS source_id, CAST(s.configured_by AS text) AS referenced_id
FROM user_permission_configurations s LEFT JOIN users t ON t.id = s.configured_by
WHERE s.configured_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'attachments.uploaded_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.uploaded_by AS text) AS referenced_id
FROM attachments s LEFT JOIN users t ON t.id = s.uploaded_by
WHERE s.uploaded_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registrations.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM registrations s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'residency_records.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'residency_records.registration_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.room_transfer_request_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_transfer_request_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN room_transfer_requests t ON t.id = s.room_transfer_request_id
WHERE s.room_transfer_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'residency_records.room_checkout_request_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_checkout_request_id AS text) AS referenced_id
FROM residency_records s LEFT JOIN room_checkout_requests t ON t.id = s.room_checkout_request_id
WHERE s.room_checkout_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'check_in_records.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'check_in_records.room_transfer_request_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_transfer_request_id AS text) AS referenced_id
FROM check_in_records s LEFT JOIN room_transfer_requests t ON t.id = s.room_transfer_request_id
WHERE s.room_transfer_request_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'beds.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM beds s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'campaign_term_reminders.campaign_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.campaign_id AS text) AS referenced_id
FROM campaign_term_reminders s LEFT JOIN registration_campaigns t ON t.id = s.campaign_id
WHERE s.campaign_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_transfer_requests.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_transfer_requests.origin_check_in_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.origin_check_in_id AS text) AS referenced_id
FROM room_transfer_requests s LEFT JOIN check_in_records t ON t.id = s.origin_check_in_id
WHERE s.origin_check_in_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_checkout_requests.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_checkout_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'refund_log.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM refund_log s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'refund_log.refunded_by_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.refunded_by_id AS text) AS referenced_id
FROM refund_log s LEFT JOIN users t ON t.id = s.refunded_by_id
WHERE s.refunded_by_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'bills.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM bills s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'bill_payment_attempts.sepay_transaction_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM bill_payment_attempts s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'registration_payment_attempts.sepay_transaction_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM registration_payment_attempts s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'sepay_transactions.registration_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.registration_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN registrations t ON t.id = s.registration_id
WHERE s.registration_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'sepay_transactions.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN bills t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'sepay_transactions.room_utility_bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_utility_bill_id AS text) AS referenced_id
FROM sepay_transactions s LEFT JOIN room_utility_bill t ON t.id = s.room_utility_bill_id
WHERE s.room_utility_bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN bills t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'support_maintenance_requests.origin_check_in_asset_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.origin_check_in_asset_id AS text) AS referenced_id
FROM support_maintenance_requests s LEFT JOIN assets t ON t.id = s.origin_check_in_asset_id
WHERE s.origin_check_in_asset_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.room_id' AS relationship, CAST(s.room_id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.representative_id' AS relationship, CAST(s.room_id AS text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_account.proposed_representative_id' AS relationship, CAST(s.room_id AS text) AS source_id, CAST(s.proposed_representative_id AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN students t ON t.user_id = s.proposed_representative_id
WHERE s.proposed_representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_account.proposed_by' AS relationship, CAST(s.room_id AS text) AS source_id, CAST(s.proposed_by AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN users t ON t.id = s.proposed_by
WHERE s.proposed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_account.debt_confirmed_by' AS relationship, CAST(s.room_id AS text) AS source_id, CAST(s.debt_confirmed_by AS text) AS referenced_id
FROM room_utility_account s LEFT JOIN users t ON t.id = s.debt_confirmed_by
WHERE s.debt_confirmed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.schedule_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.schedule_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN room_utility_schedule t ON t.id = s.schedule_id
WHERE s.schedule_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.representative_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_bill.paid_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.paid_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN students t ON t.user_id = s.paid_by
WHERE s.paid_by IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_bill.service_action_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.service_action_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN users t ON t.id = s.service_action_by
WHERE s.service_action_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.cash_collected_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.cash_collected_by AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN users t ON t.id = s.cash_collected_by
WHERE s.cash_collected_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_handover.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_handover.previous_representative_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.previous_representative_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN students t ON t.user_id = s.previous_representative_id
WHERE s.previous_representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_handover.representative_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.representative_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN students t ON t.user_id = s.representative_id
WHERE s.representative_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_handover.actor_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.actor_id AS text) AS referenced_id
FROM room_utility_handover s LEFT JOIN users t ON t.id = s.actor_id
WHERE s.actor_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_payment_attempt.transaction_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.transaction_id AS text) AS referenced_id
FROM room_utility_payment_attempt s LEFT JOIN sepay_transactions t ON t.id = s.transaction_id
WHERE s.transaction_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_report.reporter_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.reporter_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN students t ON t.user_id = s.reporter_id
WHERE s.reporter_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_report.accused_student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.accused_student_id AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN students t ON t.user_id = s.accused_student_id
WHERE s.accused_student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_report.reviewed_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.reviewed_by AS text) AS referenced_id
FROM room_utility_report s LEFT JOIN users t ON t.id = s.reviewed_by
WHERE s.reviewed_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_violation.report_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.report_id AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN room_utility_report t ON t.id = s.report_id
WHERE s.report_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_violation.revoked_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.revoked_by AS text) AS referenced_id
FROM room_utility_violation s LEFT JOIN users t ON t.id = s.revoked_by
WHERE s.revoked_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.student_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.student_id AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN students t ON t.user_id = s.student_id
WHERE s.student_id IS NOT NULL AND t.user_id IS NULL
UNION ALL
SELECT 'room_utility_discipline_proposal.handled_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.handled_by AS text) AS referenced_id
FROM room_utility_discipline_proposal s LEFT JOIN users t ON t.id = s.handled_by
WHERE s.handled_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_notification.bill_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.bill_id AS text) AS referenced_id
FROM room_utility_notification s LEFT JOIN room_utility_bill t ON t.id = s.bill_id
WHERE s.bill_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_schedule.created_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.created_by AS text) AS referenced_id
FROM room_utility_schedule s LEFT JOIN users t ON t.id = s.created_by
WHERE s.created_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_devices.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM iot_devices s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.room_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.room_id AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN rooms t ON t.id = s.room_id
WHERE s.room_id IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.acknowledged_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.acknowledged_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.acknowledged_by
WHERE s.acknowledged_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.resolved_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.resolved_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.resolved_by
WHERE s.resolved_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'iot_incidents.verdict_by' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.verdict_by AS text) AS referenced_id
FROM iot_incidents s LEFT JOIN users t ON t.id = s.verdict_by
WHERE s.verdict_by IS NOT NULL AND t.id IS NULL
UNION ALL
SELECT 'room_utility_bill.sepay_transaction_id' AS relationship, CAST(s.id AS text) AS source_id, CAST(s.sepay_transaction_id AS text) AS referenced_id
FROM room_utility_bill s LEFT JOIN sepay_transactions t ON t.id = s.sepay_transaction_id
WHERE s.sepay_transaction_id IS NOT NULL AND t.id IS NULL
ORDER BY relationship, source_id;
