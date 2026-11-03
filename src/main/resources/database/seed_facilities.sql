-- Dữ liệu giả lập cho phân hệ Cơ sở vật chất (Buildings / Floors / Rooms / Beds / Assets).
-- Toàn bộ câu lệnh đều idempotent (dùng ON CONFLICT hoặc WHERE NOT EXISTS) vì
-- spring.sql.init.mode=always sẽ chạy lại file này mỗi lần ứng dụng khởi động.
--
-- Logic dữ liệu:
--   * Mã phòng (A101, A102, B201, ...) khớp với cột students.room_number đã seed ở seed.sql,
--     để dữ liệu giường (bed) và dữ liệu sinh viên nhất quán với nhau.
--   * Sinh viên có status = RESERVED hoặc INACTIVE (20260003, 20260007, 20260009) không được gán giường
--     nào, đúng với nghiệp vụ: RESERVED = chưa nhận phòng, INACTIVE = đã rời ký túc xá.
--   * Mỗi phòng có nhiều giường theo capacity nhưng chỉ 1 giường có người ở (occupants=1),
--     phản ánh thực tế ký túc xá luôn còn giường trống để xếp phòng mới.

-- =====================================================================================
-- 1. BUILDINGS
-- =====================================================================================
INSERT INTO buildings (id, name, status, base_room_price, created_at, updated_at)
SELECT gen_random_uuid(), b.name, b.status, b.base_room_price, NOW(), NOW()
FROM (VALUES
    ('Tòa A', 'ACTIVE',   1500000::numeric),
    ('Tòa B', 'ACTIVE',   1400000::numeric),
    ('Tòa C', 'ACTIVE',   1600000::numeric),
    ('Tòa D', 'INACTIVE', 1200000::numeric)
) AS b(name, status, base_room_price)
WHERE NOT EXISTS (SELECT 1 FROM buildings existing WHERE existing.name = b.name);

-- =====================================================================================
-- 2. FLOORS
-- =====================================================================================
INSERT INTO floors (id, name, symbol, building_id, status, template, base_room_price, created_at, updated_at)
SELECT gen_random_uuid(), f.name, f.symbol, bld.id, f.status, f.template, f.base_room_price, NOW(), NOW()
FROM (VALUES
    ('Tòa A', 'Tầng 1', 'T1', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa A', 'Tầng 2', 'T2', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa A', 'Tầng 3', 'T3', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa B', 'Tầng 1', 'T1', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa B', 'Tầng 2', 'T2', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa B', 'Tầng 3', 'T3', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa C', 'Tầng 1', 'T1', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa C', 'Tầng 2', 'T2', 'ACTIVE', 'layout-1', NULL::numeric),
    ('Tòa C', 'Tầng 3', 'T3', 'ACTIVE', 'layout-1', NULL::numeric)
) AS f(building_name, name, symbol, status, template, base_room_price)
JOIN buildings bld ON bld.name = f.building_name
WHERE NOT EXISTS (
    SELECT 1 FROM floors existing
    WHERE existing.building_id = bld.id AND existing.symbol = f.symbol
);

-- Regulation categories are business metadata in PostgreSQL. Document binaries are
-- stored in Cloudinary and searchable chunks/vectors are stored by the AI service in MongoDB.
INSERT INTO regulation_categories (id, name, display_order, created_at, updated_at) VALUES
    ('3d5e8761-0a22-4ad0-bdde-1be94df40001', 'Nội quy chung', 10, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40002', 'An ninh - An toàn', 20, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40003', 'Điện nước - Thiết bị', 30, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40004', 'Vệ sinh - Môi trường', 40, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40005', 'Khách ra vào', 50, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40006', 'Xử lý vi phạm', 60, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40007', 'Học tập & Sinh hoạt', 70, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40008', 'Dịch vụ - Tiện ích', 80, NOW(), NOW()),
    ('3d5e8761-0a22-4ad0-bdde-1be94df40009', 'Khác', 90, NOW(), NOW())
ON CONFLICT (name) DO NOTHING;

-- =====================================================================================
-- 3. ROOMS
-- =====================================================================================
INSERT INTO rooms (id, code, floor_id, type, area, capacity, has_bunk_beds, status, price, notes, created_at, updated_at)
SELECT gen_random_uuid(), rd.code, fl.id, rd.type, rd.area, rd.capacity, rd.has_bunk_beds, rd.status, rd.price, rd.notes, NOW(), NOW()
FROM (VALUES
    ('A101', 'Tòa A', 'T1', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1600000::numeric, NULL),
    ('A102', 'Tòa A', 'T1', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1600000::numeric, NULL),
    ('A103', 'Tòa A', 'T1', 'Phòng 2 người', 12::numeric, 2, FALSE, 'ACTIVE',      1900000::numeric, NULL),
    ('A104', 'Tòa A', 'T1', 'Phòng 4 người', 18::numeric, 4, TRUE,  'EMPTY',       1600000::numeric, NULL),
    ('A201', 'Tòa A', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'EMPTY',       1600000::numeric, NULL),
    ('A202', 'Tòa A', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'MAINTENANCE', 1600000::numeric, 'Đang sửa hệ thống điện, tạm ngưng nhận sinh viên'),
    ('A203', 'Tòa A', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1600000::numeric, NULL),
    ('A204', 'Tòa A', 'T2', 'Phòng 2 người', 12::numeric, 2, FALSE, 'ACTIVE',      1900000::numeric, NULL),
    ('A205', 'Tòa A', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1600000::numeric, 'Phòng demo bất thường rò rỉ nước'),
    ('A301', 'Tòa A', 'T3', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1600000::numeric, NULL),
    ('A302', 'Tòa A', 'T3', 'Phòng 4 người', 18::numeric, 4, TRUE,  'EMPTY',       1600000::numeric, NULL),
    ('A303', 'Tòa A', 'T3', 'Phòng 6 người', 24::numeric, 6, TRUE,  'ACTIVE',      1300000::numeric, NULL),
    ('B101', 'Tòa B', 'T1', 'Phòng 4 người', 16::numeric, 4, TRUE,  'EMPTY',       1500000::numeric, NULL),
    ('B102', 'Tòa B', 'T1', 'Phòng 4 người', 16::numeric, 4, TRUE,  'EMPTY',       1500000::numeric, NULL),
    ('B103', 'Tòa B', 'T1', 'Phòng 4 người', 16::numeric, 4, TRUE,  'ACTIVE',      1500000::numeric, NULL),
    ('B104', 'Tòa B', 'T1', 'Phòng 2 người', 12::numeric, 2, FALSE, 'ACTIVE',      1800000::numeric, NULL),
    ('B201', 'Tòa B', 'T2', 'Phòng 4 người', 16::numeric, 4, TRUE,  'ACTIVE',      1500000::numeric, NULL),
    ('B202', 'Tòa B', 'T2', 'Phòng 6 người', 22::numeric, 6, TRUE,  'ACTIVE',      1300000::numeric, NULL),
    ('B203', 'Tòa B', 'T2', 'Phòng 4 người', 16::numeric, 4, TRUE,  'EMPTY',       1500000::numeric, NULL),
    ('B204', 'Tòa B', 'T2', 'Phòng 4 người', 16::numeric, 4, TRUE,  'MAINTENANCE', 1500000::numeric, 'Đang thay thế lavabo và vòi sen'),
    ('B301', 'Tòa B', 'T3', 'Phòng 4 người', 16::numeric, 4, TRUE,  'ACTIVE',      1500000::numeric, NULL),
    ('B302', 'Tòa B', 'T3', 'Phòng 6 người', 22::numeric, 6, TRUE,  'ACTIVE',      1300000::numeric, NULL),
    ('C101', 'Tòa C', 'T1', 'Phòng 2 người', 14::numeric, 2, FALSE, 'EMPTY',       2000000::numeric, NULL),
    ('C102', 'Tòa C', 'T1', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1700000::numeric, NULL),
    ('C201', 'Tòa C', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'EMPTY',       1700000::numeric, NULL),
    ('C202', 'Tòa C', 'T2', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1700000::numeric, NULL),
    ('C203', 'Tòa C', 'T2', 'Phòng 2 người', 14::numeric, 2, FALSE, 'ACTIVE',      2000000::numeric, NULL),
    ('C301', 'Tòa C', 'T3', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1700000::numeric, NULL),
    ('C302', 'Tòa C', 'T3', 'Phòng 4 người', 18::numeric, 4, TRUE,  'ACTIVE',      1700000::numeric, NULL),
    ('C303', 'Tòa C', 'T3', 'Phòng 6 người', 24::numeric, 6, TRUE,  'EMPTY',       1400000::numeric, NULL)
) AS rd(code, building_name, floor_symbol, type, area, capacity, has_bunk_beds, status, price, notes)
JOIN buildings bld ON bld.name = rd.building_name
JOIN floors fl ON fl.building_id = bld.id AND fl.symbol = rd.floor_symbol
ON CONFLICT (code) DO NOTHING;

-- =====================================================================================
-- 4. BEDS (sinh tự động theo capacity của từng phòng, giường 01 gán cho sinh viên đang ở
--    đúng theo students.room_number đã seed sẵn; các phòng maintenance thì toàn bộ giường
--    ở trạng thái maintenance)
-- =====================================================================================
INSERT INTO beds (id, code, room_id, status, student_id, created_at, updated_at)
SELECT
    gen_random_uuid(),
    LPAD(gs::text, 2, '0'),
    r.id,
    CASE
        WHEN gs = 1 AND rd.occupant_username IS NOT NULL THEN 'OCCUPIED'
        WHEN rd.default_bed_status IS NOT NULL THEN rd.default_bed_status
        ELSE 'AVAILABLE'
    END,
    CASE WHEN gs = 1 THEN occ.id ELSE NULL END,
    NOW(),
    NOW()
FROM (VALUES
    ('A101', 4, '22721461', NULL),
    ('A102', 4, '22715701', NULL),
    ('A103', 2, '20260005', NULL),
    ('A104', 4, NULL,       NULL),
    ('A201', 4, NULL,       NULL),
    ('A202', 4, NULL,       'MAINTENANCE'),
    ('A203', 4, '20260001', NULL),
    ('A204', 2, '20260002', NULL),
    ('A205', 4, NULL,       NULL),
    ('A301', 4, NULL,       NULL),
    ('A302', 4, NULL,       NULL),
    ('A303', 6, NULL,       NULL),
    ('B101', 4, NULL,       NULL),
    ('B102', 4, NULL,       NULL),
    ('B103', 4, NULL,       NULL),
    ('B104', 2, NULL,       NULL),
    ('B201', 4, '20260004', NULL),
    ('B202', 6, '20260006', NULL),
    ('B203', 4, NULL,       NULL),
    ('B204', 4, NULL,       'MAINTENANCE'),
    ('B301', 4, NULL,       NULL),
    ('B302', 6, NULL,       NULL),
    ('C101', 2, NULL,       NULL),
    ('C102', 4, NULL,       NULL),
    ('C201', 4, NULL,       NULL),
    ('C202', 4, NULL,       NULL),
    ('C203', 2, NULL,       NULL),
    ('C301', 4, '20260008', NULL),
    ('C302', 4, '20260010', NULL),
    ('C303', 6, NULL,       NULL)
) AS rd(room_code, capacity, occupant_username, default_bed_status)
JOIN rooms r ON r.code = rd.room_code
CROSS JOIN LATERAL generate_series(1, rd.capacity) AS gs
LEFT JOIN users occ ON occ.username = rd.occupant_username
WHERE NOT EXISTS (
    SELECT 1 FROM beds existing
    WHERE existing.room_id = r.id AND existing.code = LPAD(gs::text, 2, '0')
);

-- =====================================================================================
-- 5. ASSETS
-- =====================================================================================
INSERT INTO assets (id, code, name, type, building_id, floor_id, room_id, condition, status, in_use_date, notes, created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), ad.code, ad.name, ad.type, bld.id, fl.id, rm.id, ad.condition, ad.status, ad.in_use_date, ad.notes, ad.created_by, NOW(), ad.created_by, NOW()
FROM (VALUES
    ('TS-A-GEN',      'Máy phát điện dự phòng',        'GENERATOR',         'Tòa A', NULL, NULL,   'GOOD',        'ACTIVE',   '2023-01-10'::date, 'Bảo trì định kỳ 6 tháng/lần', 'admin'),
    ('TS-A-PUMP',     'Máy bơm nước Tòa A',             'WATER_PUMP',        'Tòa A', NULL, NULL,   'GOOD',        'ACTIVE',   '2023-01-10'::date, NULL, 'admin'),
    ('TS-A-T1-EXT',   'Bình chữa cháy Tầng 1 - Tòa A',  'FIRE_EXTINGUISHER', 'Tòa A', 'T1', NULL,   'GOOD',        'ACTIVE',   '2023-02-01'::date, NULL, 'admin'),
    ('TS-A-T2-EXT',   'Bình chữa cháy Tầng 2 - Tòa A',  'FIRE_EXTINGUISHER', 'Tòa A', 'T2', NULL,   'GOOD',        'ACTIVE',   '2023-02-01'::date, NULL, 'admin'),
    ('TS-A101-AC',    'Điều hòa Panasonic 1.5HP',       'AC',                'Tòa A', 'T1', 'A101', 'GOOD',        'ACTIVE',   '2023-03-01'::date, NULL, 'employee01'),
    ('TS-A101-FAN',   'Quạt trần',                      'FAN',               'Tòa A', 'T1', 'A101', 'GOOD',        'ACTIVE',   '2023-03-01'::date, NULL, 'employee01'),
    ('TS-A101-WARD',  'Tủ quần áo 4 ngăn',              'WARDROBE',          'Tòa A', 'T1', 'A101', 'GOOD',        'ACTIVE',   '2023-03-01'::date, NULL, 'employee01'),
    ('TS-A102-AC',    'Điều hòa Casper 1.5HP',          'AC',                'Tòa A', 'T1', 'A102', 'DAMAGED',     'ACTIVE',   '2023-03-01'::date, 'Không lên nguồn, cần kiểm tra', 'employee01'),
    ('TS-A102-TABLE', 'Bàn học gấp',                    'TABLE',             'Tòa A', 'T1', 'A102', 'GOOD',        'ACTIVE',   '2023-03-01'::date, NULL, 'employee01'),
    ('TS-A103-AC',    'Điều hòa LG 1HP',                'AC',                'Tòa A', 'T1', 'A103', 'MAINTENANCE', 'ACTIVE',   '2022-11-15'::date, 'Đang bảo trì vệ sinh dàn lạnh', 'employee01'),
    ('TS-A202-AC',    'Điều hòa cũ (chờ thanh lý)',     'AC',                'Tòa A', 'T2', 'A202', 'DAMAGED',     'INACTIVE', '2019-05-01'::date, 'Đã tháo, chờ thanh lý', 'employee01'),
    ('TS-B201-AC',    'Điều hòa Daikin 1.5HP',          'AC',                'Tòa B', 'T2', 'B201', 'GOOD',        'ACTIVE',   '2023-04-10'::date, NULL, 'employee01'),
    ('TS-B202-AC',    'Điều hòa Daikin 2HP',            'AC',                'Tòa B', 'T2', 'B202', 'GOOD',        'ACTIVE',   '2023-04-10'::date, NULL, 'employee01'),
    ('TS-B202-LADDER','Thang giường tầng',              'OTHER',             'Tòa B', 'T2', 'B202', 'GOOD',        'ACTIVE',   '2023-04-10'::date, NULL, 'employee01'),
    ('TS-C301-AC',    'Điều hòa Toshiba 1.5HP',         'AC',                'Tòa C', 'T3', 'C301', 'GOOD',        'ACTIVE',   '2023-05-20'::date, NULL, 'employee01'),
    ('TS-C302-AC',    'Điều hòa Toshiba 1.5HP',         'AC',                'Tòa C', 'T3', 'C302', 'GOOD',        'ACTIVE',   '2023-05-20'::date, NULL, 'employee01')
) AS ad(code, name, type, building_name, floor_symbol, room_code, condition, status, in_use_date, notes, created_by)
JOIN buildings bld ON bld.name = ad.building_name
LEFT JOIN floors fl ON fl.building_id = bld.id AND fl.symbol = ad.floor_symbol
LEFT JOIN rooms rm ON rm.code = ad.room_code
ON CONFLICT (code) DO NOTHING;

-- =====================================================================================
-- 6. ASSET MAINTENANCE RECORDS
-- =====================================================================================
INSERT INTO asset_maintenance_records (id, asset_id, maintenance_date, description, cost, performed_by, created_at)
SELECT gen_random_uuid(), a.id, md.maintenance_date, md.description, md.cost, md.performed_by, NOW()
FROM (VALUES
    ('TS-A103-AC', '2026-06-15'::date, 'Vệ sinh dàn lạnh, bơm gas',                                  150000::numeric, 'Nguyễn Văn Bảo (kỹ thuật)'),
    ('TS-A102-AC', '2026-08-20'::date, 'Ghi nhận sự cố không lên nguồn, chờ linh kiện thay thế',      NULL::numeric,   'Nguyễn Văn Bảo (kỹ thuật)'),
    ('TS-A202-AC', '2025-12-01'::date, 'Kiểm tra tổng thể trước khi thanh lý',                        0::numeric,      'Trần Thị Thanh Mai')
) AS md(asset_code, maintenance_date, description, cost, performed_by)
JOIN assets a ON a.code = md.asset_code
WHERE NOT EXISTS (
    SELECT 1 FROM asset_maintenance_records existing
    WHERE existing.asset_id = a.id AND existing.description = md.description
);

-- 7. DEFAULT IOT DEVICES: the same 30 identities as IotDeviceService startup defaults.
-- Run after rooms. Existing registrations/configuration are never overwritten.
INSERT INTO iot_devices (
    id, device_id, name, type, room_id, room_code, physical_installed, building_code, floor,
    ip_address, mac_address, firmware_version, status, notes, created_at, updated_at, last_ping_at
)
SELECT gen_random_uuid(), 'ESP32_IOT_' || lpad(d.ordinal::text,2,'0'),
    'Bộ đo điện nước thông minh P.' || d.room_code, 'ENERGY_WATER_METER', r.id, r.code,
    d.mode='REAL', d.building_code, d.floor,
    '192.168.1.' || (149+d.ordinal)::text,
    '24:6F:28:B2:' || upper(lpad(to_hex(d.ordinal/256),2,'0')) || ':' || upper(lpad(to_hex(d.ordinal%256),2,'0')),
    'v1.2.0-pzem-flow', CASE WHEN d.mode='REAL' THEN 'ONLINE' ELSE d.mode END,
    CASE d.mode
        WHEN 'REAL' THEN 'Thiết bị PHẦN CỨNG THẬT ESP32 + PZEM-004T + YF-S201 gắn tại phòng ' || r.code
        WHEN 'OFFLINE' THEN 'Thiết bị tạm ngắt kết nối do phòng đang bảo trì kỹ thuật'
        WHEN 'WARNING' THEN 'Thiết bị ghi nhận cảnh báo bất thường rò rỉ nước đêm'
        ELSE 'Module công tơ điện nước thông minh IoT phòng ' || r.code
    END, NOW(), NOW(), NOW()
FROM (VALUES
    (1,'A101','A',1,'REAL'),
    (2,'A102','A',1,'ONLINE'),
    (3,'A103','A',1,'ONLINE'),
    (4,'A104','A',1,'ONLINE'),
    (5,'A201','A',2,'ONLINE'),
    (6,'A202','A',2,'OFFLINE'),
    (7,'A203','A',2,'ONLINE'),
    (8,'A204','A',2,'ONLINE'),
    (9,'A205','A',2,'WARNING'),
    (10,'A301','A',3,'ONLINE'),
    (11,'A302','A',3,'ONLINE'),
    (12,'A303','A',3,'ONLINE'),
    (13,'B101','B',1,'ONLINE'),
    (14,'B102','B',1,'ONLINE'),
    (15,'B103','B',1,'ONLINE'),
    (16,'B104','B',1,'ONLINE'),
    (17,'B201','B',2,'ONLINE'),
    (18,'B202','B',2,'ONLINE'),
    (19,'B203','B',2,'ONLINE'),
    (20,'B204','B',2,'OFFLINE'),
    (21,'B301','B',3,'ONLINE'),
    (22,'B302','B',3,'ONLINE'),
    (23,'C101','C',1,'ONLINE'),
    (24,'C102','C',1,'ONLINE'),
    (25,'C201','C',2,'ONLINE'),
    (26,'C202','C',2,'ONLINE'),
    (27,'C203','C',2,'ONLINE'),
    (28,'C301','C',3,'ONLINE'),
    (29,'C302','C',3,'ONLINE'),
    (30,'C303','C',3,'ONLINE')
) d(ordinal,room_code,building_code,floor,mode)
JOIN rooms r ON r.code=d.room_code
ON CONFLICT (device_id) DO NOTHING;
