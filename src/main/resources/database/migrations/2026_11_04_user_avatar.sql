-- Ảnh đại diện của tài khoản (mọi vai trò). Chạy được nhiều lần; không đụng dữ liệu cũ.
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url VARCHAR(500);
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_public_id VARCHAR(255);
