-- TEST FIXTURE ONLY. Business rows in the original (a4265d8) PostgreSQL schema, including the legacy values
-- that the "connect all tables" migration converts: role_permissions.granted_by = 'SYSTEM',
-- room_utility_report.representative_id = '', and usernames in regulation/tariff audit columns.
INSERT INTO users (id, is_active, created_at, full_name, password_hash, role, username, email, phone, gender) VALUES
 ('U-ADMIN', true, '2025-01-01T00:00:00Z', 'Quản trị viên', 'x', 'ADMIN', 'admin', 'admin@test.local', '0900000000', 'MALE'),
 ('U-EMP', true, '2025-01-01T00:00:00Z', 'Nhân viên Một', 'x', 'EMPLOYEE', 'emp1', 'emp1@test.local', '0900000001', 'FEMALE'),
 ('U-S1', true, '2025-01-01T00:00:00Z', 'Nguyễn Văn A', 'x', 'STUDENT', 's1', 's1@test.local', '0911111111', 'MALE'),
 ('U-S2', true, '2025-01-01T00:00:00Z', 'Trần Văn B', 'x', 'STUDENT', 's2', 's2@test.local', '0922222222', 'MALE');
INSERT INTO employees (user_id, employee_code, position, status) VALUES ('U-EMP', 'NV001', 'Quản lý tòa', 'ACTIVE');
INSERT INTO students (user_id, student_code, status, dorm_financial_status, updated_at) VALUES
 ('U-S1', 'SV001', 'ACTIVE', 'CLEARED', '2025-01-01T00:00:00Z'),
 ('U-S2', 'SV002', 'ACTIVE', 'CLEARED', '2025-01-01T00:00:00Z');
INSERT INTO student_emergency_contacts (id, created_at, full_name, phone, relationship, updated_at, student_id) VALUES
 ('EC1', '2025-01-01T00:00:00Z', 'Nguyễn Văn Bố', '0988888888', 'Bố', '2025-01-01T00:00:00Z', 'U-S1');
INSERT INTO refresh_tokens (id, client, created_at, expires_at, revoked, token_hash, user_id) VALUES
 ('RT1', 'WEB', '2025-01-01T00:00:00Z', '2030-01-01T00:00:00Z', false, 'hash', 'U-S1');
INSERT INTO password_reset_requests (id, attempts, channel, created_at, destination_hash, expires_at, otp_hash, user_id) VALUES
 ('PR1', 0, 'EMAIL', '2025-01-01T00:00:00Z', 'a', '2025-01-01T00:10:00Z', 'b', 'U-S2');

INSERT INTO permission_configurations (id, initialized_at) VALUES ('RBAC_V1', '2025-01-01T00:00:00Z'), ('RBAC_STUDENT_V1', '2025-01-01T00:00:00Z');
INSERT INTO role_permissions (id, granted_at, granted_by, permission_code, role) VALUES
 ('RP1', '2025-01-01T00:00:00Z', 'SYSTEM', 'hoa_don.xem', 'EMPLOYEE'),
 ('RP2', '2025-01-01T00:00:00Z', 'SYSTEM', 'nhan_phong.xem', 'STUDENT'),
 ('RP3', '2025-02-01T00:00:00Z', 'U-ADMIN', 'dang_ky.xem', 'EMPLOYEE');
INSERT INTO user_permissions (id, granted_at, permission_code, granted_by, user_id) VALUES
 ('UP1', '2025-01-01T00:00:00Z', 'hoa_don.xem', 'U-ADMIN', 'U-EMP');
INSERT INTO user_permission_configurations (user_id, configured_at, configured_by) VALUES ('U-EMP', '2025-01-01T00:00:00Z', 'U-ADMIN');
INSERT INTO attachments (id, cloudinary_public_id, cloudinary_url, created_at, kind, original_name, resource_type, size_bytes, uploaded_by) VALUES
 ('AT1', 'sdms/at1', 'https://example.invalid/at1.jpg', '2025-10-01T00:00:00Z', 'IMAGE', 'a.jpg', 'image', 10, 'U-S1');

INSERT INTO buildings (id, base_room_price, created_at, name, status, updated_at) VALUES ('B1', 1000000, '2025-01-01T00:00:00Z', 'Tòa A', 'ACTIVE', '2025-01-01T00:00:00Z');
INSERT INTO floors (id, created_at, name, status, updated_at, building_id) VALUES ('F1', '2025-01-01T00:00:00Z', 'Tầng 1', 'ACTIVE', '2025-01-01T00:00:00Z', 'B1');
INSERT INTO rooms (id, capacity, code, created_at, has_bunk_beds, status, updated_at, building_id, floor_id) VALUES
 ('R1', 4, 'A101', '2025-01-01T00:00:00Z', false, 'ACTIVE', '2025-01-01T00:00:00Z', 'B1', 'F1'),
 ('R2', 4, 'A102', '2025-01-01T00:00:00Z', false, 'ACTIVE', '2025-01-01T00:00:00Z', 'B1', 'F1');
INSERT INTO beds (id, code, created_at, status, updated_at, room_id, student_id) VALUES
 ('BD1', '1', '2025-01-01T00:00:00Z', 'OCCUPIED', '2025-01-01T00:00:00Z', 'R1', 'U-S1'),
 ('BD2', '2', '2025-01-01T00:00:00Z', 'OCCUPIED', '2025-01-01T00:00:00Z', 'R1', 'U-S2'),
 ('BD3', '1', '2025-01-01T00:00:00Z', 'AVAILABLE', '2025-01-01T00:00:00Z', 'R2', NULL);
INSERT INTO assets (id, code, condition, created_at, name, status, type, updated_at, room_id) VALUES
 ('A1', 'TS-001', 'GOOD', '2025-01-01T00:00:00Z', 'Quạt', 'ACTIVE', 'FAN', '2025-01-01T00:00:00Z', 'R1');
INSERT INTO asset_maintenance_records (id, created_at, maintenance_date, asset_id) VALUES ('AM1', '2025-03-01T00:00:00Z', '2025-03-01', 'A1');

INSERT INTO registration_campaigns (id, code, created_at, name, scope_type, updated_at, version) VALUES
 ('C1', 'DOT1', '2025-01-01T00:00:00Z', 'Đợt 1', 'ALL_BUILDINGS', '2025-01-01T00:00:00Z', 0);
INSERT INTO registration_campaign_audiences (id, audience_code, created_at, updated_at, campaign_id) VALUES ('CA1', 'K18', '2025-01-01T00:00:00Z', '2025-01-01T00:00:00Z', 'C1');
INSERT INTO registration_campaign_building_quotas (id, quota, building_id, campaign_id) VALUES ('CQ1', 40, 'B1', 'C1');
INSERT INTO registration_campaign_buildings (campaign_id, building_id) VALUES ('C1', 'B1');
INSERT INTO campaign_reminder_configurations (id) VALUES ('DEFAULT');
INSERT INTO campaign_reminder_milestones (configuration_id, days_before, display_order) VALUES ('DEFAULT', 14, 0);
INSERT INTO campaign_term_reminders (id, kind, milestone, sent_at, campaign_id) VALUES ('CTR1', 'NEXT_CAMPAIGN', 14, '2025-02-01T00:00:00Z', 'C1');
INSERT INTO registrations (id, bed_handover_pending, created_at, status, total_amount, updated_at, bed_id, building_id, campaign_id, floor_id, room_id, student_id) VALUES
 ('REG1', false, '2025-02-01T00:00:00Z', 'APPROVED', 1, '2025-02-01T00:00:00Z', 'BD1', 'B1', 'C1', 'F1', 'R1', 'U-S1');
INSERT INTO residency_records (id, created_at, effective_date, record_type, bed_id, room_id, registration_id, student_id) VALUES
 ('RR1', '2025-09-01T00:00:00Z', '2025-09-01T00:00:00Z', 'NEW', 'BD1', 'R1', 'REG1', 'U-S1');
INSERT INTO check_in_records (id, check_in_type, created_at, expected_check_in_date, has_signature, status, stay_start_date, updated_at, bed_id, registration_id, room_id, student_id) VALUES
 ('CI1', 'REGISTRATION', '2025-08-20T00:00:00Z', '2025-09-01', true, 'COMPLETED', '2025-09-01', '2025-09-01T00:00:00Z', 'BD1', 'REG1', 'R1', 'U-S1');
INSERT INTO check_in_asset_evaluations (id, created_at, status, updated_at, asset_id, check_in_record_id) VALUES
 ('EV1', '2025-09-01T00:00:00Z', 'OK', '2025-09-01T00:00:00Z', 'A1', 'CI1');
INSERT INTO registration_payment_attempts (id, amount_vnd, created_at, payment_code, qr_expires_at, status, updated_at, registration_id, sepay_transaction_id) VALUES
 ('RPA1', 1, '2025-02-01T00:00:00Z', 'DK1', '2025-02-02T00:00:00Z', 'PAID', '2025-02-01T00:00:00Z', 'REG1', 9002);

INSERT INTO support_maintenance_requests (id, created_at, description, issue_location, issue_type, priority, reopen_count, source, status, submitted_at, title, updated_at, room_id, student_id, bill_id, origin_check_in_asset_id) VALUES
 ('M1', '2025-10-01T00:00:00Z', 'd', 'ROOM', 'ELECTRICAL', 'LOW', 0, 'CHECK_IN', 'REPAIRED', '2025-10-01T00:00:00Z', 't', '2025-10-01T00:00:00Z', 'R1', 'U-S1', 'BL1', 'A1');
INSERT INTO bills (id, amount, bill_type, created_at, source_id, source_type, status, title, updated_at, student_id) VALUES
 ('BL1', 1, 'MAINTENANCE_COST', '2025-10-02T00:00:00Z', 'M1', 'SUPPORT_MAINTENANCE_REQUEST', 'PENDING', 'Phí sửa', '2025-10-02T00:00:00Z', 'U-S1');
INSERT INTO bill_payment_attempts (id, amount_vnd, created_at, payment_code, qr_expires_at, status, updated_at, bill_id, sepay_transaction_id) VALUES
 ('BPA1', 1, '2025-10-03T00:00:00Z', 'HD1', '2025-10-03T01:00:00Z', 'PAID', '2025-10-03T00:00:00Z', 'BL1', 9001);
INSERT INTO room_transfer_requests (id, created_at, reason, refund_confirmed, settlement_required, status, submitted_at, updated_at, desired_bed_id, desired_building_id, desired_room_id, origin_check_in_id, student_id, price_difference_acknowledged) VALUES
 ('T1', '2025-10-02T00:00:00Z', 'r', false, false, 'PENDING', '2025-10-02T00:00:00Z', '2025-10-02T00:00:00Z', 'BD3', 'B1', 'R2', 'CI1', 'U-S1', false);
INSERT INTO room_transfer_asset_evaluations (id, created_at, status, updated_at, asset_id, room_transfer_request_id) VALUES ('TE1', '2025-10-02T00:00:00Z', 'UNCHECKED', '2025-10-02T00:00:00Z', 'A1', 'T1');
INSERT INTO room_checkout_requests (id, created_at, expected_checkout_date, reason, refund_confirmed, request_type, settlement_required, status, submitted_at, updated_at, bed_id, building_id, room_id, student_id) VALUES
 ('CO1', '2025-10-03T00:00:00Z', '2030-11-01', 'r', false, 'NORMAL', false, 'PENDING', '2025-10-03T00:00:00Z', '2025-10-03T00:00:00Z', 'BD2', 'B1', 'R1', 'U-S2');
INSERT INTO room_checkout_asset_evaluations (id, created_at, status, updated_at, asset_id, room_checkout_request_id) VALUES ('CE1', '2025-10-03T00:00:00Z', 'UNCHECKED', '2025-10-03T00:00:00Z', 'A1', 'CO1');
INSERT INTO refund_log (id, amount, refund_code, refunded_at, request_id, source, student_id, refunded_by_id) VALUES
 ('RL1', 1, 'HT1', '2025-10-10T00:00:00Z', 'CO1', 'ROOM_CHECKOUT', 'U-S2', 'U-ADMIN');

INSERT INTO room_utility_schedule (id, automatic_issue, close_day, close_hour, due_hour, payment_days, created_by) VALUES ('SCH1', false, 25, 0, 23, 7, 'U-ADMIN');
INSERT INTO room_utility_account (room_id, version, representative_id, proposed_by) VALUES ('R1', 0, 'U-S1', 'U-S2');
INSERT INTO room_utility_bill (id, amount, due_at, final_settlement, issued_at, member_ids, period_from, period_to, room_code, status, version, room_id, representative_id, schedule_id, paid_by, sepay_transaction_id) VALUES
 ('UB1', 1, '2030-12-31T00:00:00Z', false, '2025-10-25T00:00:00Z', 'U-S1,U-S2', '2025-09-25T00:00:00Z', '2025-10-25T00:00:00Z', 'A101', 'PAID', 0, 'R1', 'U-S1', 'SCH1', 'U-S1', 9003);
INSERT INTO room_utility_payment_attempt (id, amount_vnd, payment_code, status, bill_id, student_id, transaction_id) VALUES ('PA1', 1, 'DN1', 'PAID', 'UB1', 'U-S1', 9003);
INSERT INTO room_utility_report (id, content, representative_id, status, bill_id, reporter_id, accused_student_id, room_id) VALUES
 ('REP-BLANK', 'Phòng chưa có trưởng phòng', '', 'PENDING', 'UB1', 'U-S2', 'U-S1', 'R1'),
 ('REP-SET', 'Trưởng phòng chưa nộp', 'U-S1', 'PENDING', 'UB1', 'U-S1', 'U-S2', 'R1');
INSERT INTO room_utility_violation (id, amount, overdue_days, reason, room_code, bill_id, room_id, student_id, report_id) VALUES
 ('V1', 1, 3, 'ROOM_UNPAID', 'A101', 'UB1', 'R1', 'U-S1', 'REP-SET');
INSERT INTO room_utility_discipline_proposal (id, reason, room_code, status, bill_id, room_id, student_id, handled_by) VALUES
 ('DP1', 'REPEATED_VIOLATIONS', 'A101', 'OPEN', 'UB1', 'R1', 'U-S1', 'U-ADMIN');
INSERT INTO room_utility_handover (id, action, actor_id, representative_id, room_id) VALUES ('H1', 'ASSIGN', 'U-ADMIN', 'U-S1', 'R1');
INSERT INTO room_utility_notification (id, content, recipient_ids, reminder, target_path, title, bill_id) VALUES ('N1', 'c', 'U-S1', false, '/x', 't', 'UB1');

INSERT INTO iot_devices (id, created_at, device_id, name, status, type, updated_at, room_id) VALUES
 ('D1', '2025-01-01T00:00:00Z', 'DEV-1', 'Bộ đo', 'ONLINE', 'METER_HUB', '2025-01-01T00:00:00Z', 'R1');
INSERT INTO iot_incidents (id, created_at, data_source, device_id, event_id, first_detected_at, last_detected_at, occurrence_count, risk_score, room_code, severity, status, type, updated_at, room_id, acknowledged_by) VALUES
 ('I1', '2025-10-20T00:00:00Z', 'REAL', 'DEV-UNREGISTERED', 'EVT-1', '2025-10-20T00:00:00Z', '2025-10-20T00:00:00Z', 1, 0.5, 'A101', 'WARNING', 'ACKNOWLEDGED', 'OVERLOAD', '2025-10-20T00:00:00Z', 'R1', 'U-ADMIN');
INSERT INTO sepay_transactions (id, processing_status, raw_payload, received_at, bill_id, registration_id, room_utility_bill_id) VALUES
 (9001, 'MATCHED', '{}', '2025-10-03T00:00:00Z', 'BL1', NULL, NULL),
 (9002, 'MATCHED', '{}', '2025-02-01T00:00:00Z', NULL, 'REG1', NULL),
 (9003, 'MATCHED', '{}', '2025-10-26T00:00:00Z', NULL, NULL, 'UB1');

INSERT INTO regulation_categories (id, created_at, display_order, name, updated_at) VALUES ('RC1', '2025-01-01T00:00:00Z', 1, 'Nội quy', '2025-01-01T00:00:00Z');
INSERT INTO regulation_documents (id, ai_document_id, ai_version, checksum, chunk_count, cloudinary_public_id, cloudinary_url, content_type, created_at, created_by, original_filename, size_bytes, status, title, updated_at, category_id) VALUES
 ('RD1', 'AI-1', 1, 'c', 1, 'sdms/rd1', 'https://example.invalid/rd1.pdf', 'application/pdf', '2025-01-01T00:00:00Z', 'admin', 'n.pdf', 10, 'PUBLISHED', 'Nội quy', '2025-01-01T00:00:00Z', 'RC1'),
 ('RD2', 'AI-2', 1, 'c', 1, 'sdms/rd2', 'https://example.invalid/rd2.pdf', 'application/pdf', '2025-01-01T00:00:00Z', 'deleted-user', 'n2.pdf', 10, 'PUBLISHED', 'Cũ', '2025-01-01T00:00:00Z', 'RC1');
INSERT INTO utility_tariff_version (id, commodity, created_at, effective_from, pricing_mode, status, updated_at, version, created_by, activated_by) VALUES
 ('TV1', 'ELECTRICITY', '2025-01-01T00:00:00Z', '2025-01-01', 'PROGRESSIVE', 'ACTIVE', '2025-01-01T00:00:00Z', 0, 'admin', 'emp1');
INSERT INTO utility_tariff_tier (id, lower_inclusive, ordinal, unit_price, tariff_id) VALUES ('TT1', 0, 0, 2000, 'TV1');
INSERT INTO chat_ai_configurations (id, allow_out_of_scope, enabled, fallback_message, language, regulations_only, tone, updated_at, welcome_message) VALUES
 ('DEFAULT', false, true, 'f', 'vi', true, 'friendly', '2025-01-01T00:00:00Z', 'w');
INSERT INTO chat_ai_data_sources (configuration_id, enabled, source_id, display_order) VALUES ('DEFAULT', true, 'regulations', 0);
INSERT INTO chat_ai_quick_questions (configuration_id, question_id, text_key, display_order) VALUES ('DEFAULT', 'q1', 'k', 0);
