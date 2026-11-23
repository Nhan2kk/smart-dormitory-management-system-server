-- Refresh token xoay vòng: lưu id token cha để chấp nhận token cũ cho tới khi token kế tiếp được dùng.
-- Chạy được nhiều lần; không đụng dữ liệu cũ.
ALTER TABLE refresh_tokens ADD COLUMN IF NOT EXISTS parent_id VARCHAR(36);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_parent_id ON refresh_tokens (parent_id);
