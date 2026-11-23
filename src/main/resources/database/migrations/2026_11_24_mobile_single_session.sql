-- Mỗi tài khoản một phiên mobile: đăng nhập mobile ở máy mới đẩy máy cũ ra. Chạy được nhiều lần.
ALTER TABLE users ADD COLUMN IF NOT EXISTS mobile_session_id VARCHAR(36);
ALTER TABLE refresh_tokens ADD COLUMN IF NOT EXISTS session_id VARCHAR(36);
