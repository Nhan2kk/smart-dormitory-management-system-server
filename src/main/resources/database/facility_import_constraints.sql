-- Chạy sau khi các báo cáo trùng mã trong preflight đã sạch.
-- Bảo vệ cả hai request import/CRUD đồng thời, không chỉ kiểm tra phía service.
CREATE UNIQUE INDEX IF NOT EXISTS uq_rooms_code_ci ON rooms(lower(code));
CREATE UNIQUE INDEX IF NOT EXISTS uq_assets_code_ci ON assets(lower(code));
CREATE UNIQUE INDEX IF NOT EXISTS uq_room_types_code_ci ON room_types(lower(code));
