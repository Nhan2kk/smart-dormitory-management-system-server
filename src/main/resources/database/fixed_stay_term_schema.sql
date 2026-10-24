-- Kỳ lưu trú cố định theo đợt đăng ký (DacTa_ThayDoi_KyLuuTru_v1). Chạy trước khi khởi động server; chạy lại nhiều
-- lần không lỗi. ddl-auto=update không bỏ được NOT NULL / đổi kiểu cột nên phải làm bằng tay ở đây.
--   * registration_campaigns : kỳ lưu trú (stay_start_date, stay_end_date) và số tháng của kỳ N (stay_months)
--   * registration_campaign_audiences : bỏ bắt buộc thời gian nhận phòng của khóa
--   * registrations : bỏ bắt buộc pricing_period; kỳ, N, số tháng phải đóng, giá tháng đang áp dụng, bàn giao giường
--   * residency_records : giá tháng đang áp dụng, ngày bắt đầu ở
--   * room_checkout_requests : loại yêu cầu NORMAL / TERM_END; total_months lẻ 0,5
--   * campaign_term_reminders : dấu đã nhắc (chống nhắc trùng)
--   * check_in_records : đã nhắc chưa nhận phòng

ALTER TABLE registration_campaigns
    ADD COLUMN IF NOT EXISTS stay_start_date DATE,
    ADD COLUMN IF NOT EXISTS stay_end_date DATE,
    ADD COLUMN IF NOT EXISTS stay_months NUMERIC(4, 1);

ALTER TABLE registration_campaign_audiences ALTER COLUMN check_in_start DROP NOT NULL;
ALTER TABLE registration_campaign_audiences ALTER COLUMN check_in_end DROP NOT NULL;

ALTER TABLE registrations ALTER COLUMN pricing_period DROP NOT NULL;
ALTER TABLE registrations
    ADD COLUMN IF NOT EXISTS stay_start_date DATE,
    ADD COLUMN IF NOT EXISTS stay_end_date DATE,
    ADD COLUMN IF NOT EXISTS total_months NUMERIC(4, 1),
    ADD COLUMN IF NOT EXISTS billed_months NUMERIC(4, 1),
    ADD COLUMN IF NOT EXISTS monthly_price NUMERIC(15, 0),
    ADD COLUMN IF NOT EXISTS bed_handover_pending BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS bed_handed_over_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE registrations DROP CONSTRAINT IF EXISTS registrations_pricing_period_check;
ALTER TABLE registrations ADD CONSTRAINT registrations_pricing_period_check
    CHECK (pricing_period IS NULL OR pricing_period IN ('SIX_MONTHS', 'ONE_YEAR'));
CREATE INDEX IF NOT EXISTS idx_registrations_bed_campaign ON registrations (bed_id, campaign_id);

ALTER TABLE residency_records
    ADD COLUMN IF NOT EXISTS monthly_price NUMERIC(15, 0),
    ADD COLUMN IF NOT EXISTS stay_start_date DATE;

ALTER TABLE room_checkout_requests
    ADD COLUMN IF NOT EXISTS request_type VARCHAR(20) NOT NULL DEFAULT 'NORMAL';
ALTER TABLE room_checkout_requests ALTER COLUMN total_months TYPE NUMERIC(4, 1);
ALTER TABLE room_checkout_requests DROP CONSTRAINT IF EXISTS room_checkout_requests_request_type_check;
ALTER TABLE room_checkout_requests ADD CONSTRAINT room_checkout_requests_request_type_check
    CHECK (request_type IN ('NORMAL', 'TERM_END'));

CREATE TABLE IF NOT EXISTS campaign_term_reminders (
    id          VARCHAR(36) PRIMARY KEY,
    campaign_id VARCHAR(36) NOT NULL,
    kind        VARCHAR(30) NOT NULL DEFAULT 'NEXT_CAMPAIGN',
    milestone   INTEGER     NOT NULL,
    sent_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_campaign_term_reminder UNIQUE (campaign_id, kind, milestone)
);

ALTER TABLE check_in_records ADD COLUMN IF NOT EXISTS reminded_at TIMESTAMP WITH TIME ZONE;

-- Chuyển đổi một lần: sinh viên đang ở lưu giá tháng đang áp dụng theo giá phòng hiện tại (mục 12.3).
UPDATE residency_records record
   SET monthly_price = room.price
  FROM rooms room
 WHERE record.room_id = room.id
   AND record.monthly_price IS NULL
   AND record.record_type <> 'CHECKOUT'
   AND record.effective_date = (
       SELECT MAX(latest.effective_date) FROM residency_records latest WHERE latest.student_id = record.student_id);
