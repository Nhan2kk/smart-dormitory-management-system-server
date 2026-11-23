-- Đổi refresh token: ghi parent_id / rotated_at thay vì thu hồi token cũ (RefreshToken.java).
-- Chạy được nhiều lần; không đụng dữ liệu cũ.
ALTER TABLE refresh_tokens ADD COLUMN IF NOT EXISTS parent_id VARCHAR(36);
ALTER TABLE refresh_tokens ADD COLUMN IF NOT EXISTS rotated_at TIMESTAMP(6) WITH TIME ZONE;
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_parent_id ON refresh_tokens (parent_id);
