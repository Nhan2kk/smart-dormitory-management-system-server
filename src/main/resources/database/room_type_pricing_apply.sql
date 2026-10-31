-- CHỈ CHẠY SAU KHI người quản trị duyệt báo cáo trong room_type_pricing_backfill.sql.
-- Không thay Registration.monthly_price, ResidencyRecord hoặc snapshot chuyển phòng.
BEGIN;
LOCK TABLE rooms IN SHARE ROW EXCLUSIVE MODE;
UPDATE rooms r SET price=rt.monthly_price,updated_at=now() FROM room_types rt
WHERE rt.id=r.room_type_id AND r.price IS DISTINCT FROM rt.monthly_price;
ALTER TABLE rooms ALTER COLUMN room_type_id SET NOT NULL;
COMMIT;
