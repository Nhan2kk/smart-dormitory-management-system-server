-- Chạy trên bản sao DB trước. Script này KHÔNG thay giá phòng hiện hữu.
CREATE TABLE IF NOT EXISTS room_types (
    id VARCHAR(36) PRIMARY KEY, code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL, capacity INT NOT NULL CHECK(capacity BETWEEN 1 AND 100),
    has_bunk_beds BOOLEAN NOT NULL DEFAULT FALSE,
    monthly_price NUMERIC(14,2) NOT NULL CHECK(monthly_price >= 0),
    description TEXT, status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS room_price_changes (
    id VARCHAR(36) PRIMARY KEY, room_type_id VARCHAR(36) NOT NULL REFERENCES room_types(id),
    old_price NUMERIC(14,2) NOT NULL, new_price NUMERIC(14,2) NOT NULL CHECK(new_price>=0),
    effective_from DATE NOT NULL, status VARCHAR(30) NOT NULL,
    reason TEXT, affected_rooms INT, changed_by VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(), applied_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_room_price_changes_pending ON room_price_changes(status,effective_from,created_at);
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS room_type_id VARCHAR(36) REFERENCES room_types(id);
CREATE INDEX IF NOT EXISTS idx_rooms_room_type ON rooms(room_type_id);
ALTER TABLE buildings ALTER COLUMN base_room_price DROP NOT NULL;
ALTER TABLE room_transfer_requests ADD COLUMN IF NOT EXISTS old_monthly_price NUMERIC(14,2);
ALTER TABLE room_transfer_requests ADD COLUMN IF NOT EXISTS new_monthly_price NUMERIC(14,2);
ALTER TABLE room_transfer_requests ADD COLUMN IF NOT EXISTS price_remaining_months NUMERIC(12,6);
ALTER TABLE room_transfer_requests ADD COLUMN IF NOT EXISTS price_total_months NUMERIC(12,6);
-- Giữ đủ phần thập phân của giá loại phòng trong snapshot, không làm tròn khi lưu.
ALTER TABLE registrations ALTER COLUMN monthly_price TYPE NUMERIC(15,2);
ALTER TABLE residency_records ALTER COLUMN monthly_price TYPE NUMERIC(15,2);

-- Các đơn chuyển phòng cũ chưa có snapshot tiếp tục dùng logic cũ;
-- không giả lập giá lịch sử từ giá hiện tại vì không chứng minh được tính đúng đắn.
