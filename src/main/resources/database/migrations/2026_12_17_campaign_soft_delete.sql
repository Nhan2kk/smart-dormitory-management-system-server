-- @statement-separator: EOF
-- Xóa mềm đợt đăng ký, bỏ trạng thái "Đã hủy". Chạy TRƯỚC khi chạy backend mới. Chạy lại nhiều lần không lỗi.
--   * is_deleted = true: đợt đã xóa, vẫn còn trong DB nhưng hệ thống không hiện và không tính khi kiểm tra trùng.
--   * Đợt đã hủy trước đây (cancelled_at) chưa có đơn: chuyển thành đã xóa.
--   * Đợt đã hủy trước đây mà có đơn (trường hợp bất thường): giữ lại, chuyển thành đã kết thúc.
--   * Cột cancelled_at không còn dùng, giữ lại để backend cũ vẫn chạy được trong lúc chuyển.
ALTER TABLE registration_campaigns ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

DO $campaign_soft_delete$
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = current_schema()
               AND table_name = 'registration_campaigns' AND column_name = 'cancelled_at') THEN
    UPDATE registration_campaigns campaign SET is_deleted = TRUE
    WHERE campaign.cancelled_at IS NOT NULL AND campaign.is_deleted = FALSE
      AND NOT EXISTS (SELECT 1 FROM registrations r WHERE r.campaign_id = campaign.id);

    UPDATE registration_campaigns campaign SET closed_early_at = campaign.cancelled_at
    WHERE campaign.cancelled_at IS NOT NULL AND campaign.closed_early_at IS NULL
      AND EXISTS (SELECT 1 FROM registrations r WHERE r.campaign_id = campaign.id);
  END IF;
END
$campaign_soft_delete$;
