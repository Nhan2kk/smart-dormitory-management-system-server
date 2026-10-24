-- Làm mới dữ liệu nghiệp vụ, GIỮ cấu hình và dữ liệu gốc (tài khoản, cơ sở vật chất, nội quy, giá...).
-- Chạy trong một transaction: lỗi ở bất kỳ câu nào thì không thay đổi gì.
-- Không dùng TRUNCATE ... CASCADE để không vô tình xóa lan sang bảng cần giữ.
-- NÊN backup trước (pg_dump) và dừng backend khi chạy.

BEGIN;

-- 1. Hồ sơ đăng ký, nhận phòng, lưu trú, chuyển phòng, trả phòng
TRUNCATE TABLE
  check_in_asset_evaluation_evidence,
  check_in_asset_evaluations,
  check_in_records,
  room_transfer_asset_evaluation_evidence,
  room_transfer_asset_evaluations,
  room_transfer_request_attachments,
  room_transfer_request_refund_proofs,
  room_transfer_requests,
  room_checkout_asset_evaluation_evidence,
  room_checkout_asset_evaluations,
  room_checkout_request_attachments,
  room_checkout_request_refund_proofs,
  room_checkout_requests,
  registration_payment_attempts,
  registrations,
  residency_records;

-- 2. Thanh toán, hóa đơn, hoàn tiền
TRUNCATE TABLE
  bill_payment_attempts,
  bills,
  sepay_transactions,
  refund_log;

-- 3. Điện nước theo phòng (lịch chốt giữ lại ở room_utility_schedule)
TRUNCATE TABLE
  room_utility_payment_attempt,
  room_utility_report,
  room_utility_violation,
  room_utility_discipline_proposal,
  room_utility_bill,
  room_utility_handover,
  room_utility_notification,
  room_utility_account;

-- 4. Yêu cầu hỗ trợ / bảo trì, sự cố IoT, lịch sử bảo trì tài sản
TRUNCATE TABLE
  support_maintenance_feedback_attachments,
  support_maintenance_request_feedback_attachments,
  support_maintenance_feedback_history,
  support_maintenance_request_attachments,
  support_maintenance_requests,
  iot_incidents,
  asset_maintenance_records;

-- 5. File đính kèm (chỉ metadata; file trên Cloudinary vẫn còn), phiên đăng nhập, quên mật khẩu
TRUNCATE TABLE
  attachments,
  refresh_tokens,
  password_reset_requests;

-- 6. Đặt lại trạng thái chỗ ở trong các bảng được giữ
UPDATE beds SET status = 'AVAILABLE', student_id = NULL WHERE status = 'OCCUPIED';
UPDATE students SET
  building = NULL,
  floor = NULL,
  room_number = NULL,
  bed_number = NULL,
  start_date = NULL,
  end_date = NULL,
  status = 'ACTIVE',
  dorm_financial_status = 'CLEARED';

COMMIT;

-- TÙY CHỌN (bỏ comment nếu muốn làm lại cả đợt đăng ký và bảng giá):
-- TRUNCATE TABLE registration_campaign_audiences, registration_campaign_building_quotas,
--   registration_campaign_buildings, registration_campaigns;
-- TRUNCATE TABLE utility_tariff_tier, utility_tariff_version;
-- TRUNCATE TABLE room_utility_schedule;
