-- Dữ liệu giả lập an toàn với tên và địa chỉ Việt Nam hợp lý.
-- Mọi tài khoản seed dùng chung password_hash với admin trong môi trường phát triển.

INSERT INTO users (
    id, username, full_name, password_hash, email, phone, address,
    gender, birth_date, role, is_active, created_at
)
VALUES
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c001', 'admin', 'Nguyễn Hoàng Nam',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'admin@sdms.local', '0900000000', 'Quận 1, TP. Hồ Chí Minh',
     'Nam', '1990-05-12', 'ADMIN', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c002', 'employee01', 'Trần Thị Thanh Mai',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'employee01@sdms.local', '0900000001', 'Thành phố Thủ Đức, TP. Hồ Chí Minh',
     'Nữ', '1996-09-21', 'EMPLOYEE', TRUE, NOW())
ON CONFLICT (username) DO NOTHING;

INSERT INTO employees (user_id, employee_code, position, status)
SELECT user_data.id, employee_data.employee_code, employee_data.position, employee_data.status
FROM (VALUES
    ('admin', 'NV0001', 'Quản trị hệ thống', 'ACTIVE'),
    ('employee01', 'NV0002', 'Nhân viên quản lý ký túc xá', 'ACTIVE')
) AS employee_data (username, employee_code, position, status)
JOIN users user_data ON user_data.username = employee_data.username
ON CONFLICT DO NOTHING;

INSERT INTO users (
    id, username, full_name, password_hash, email, phone, address,
    gender, birth_date, role, is_active, created_at
)
VALUES
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c011', 'sv001', 'Nguyễn Minh Anh',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'minhanh.sv001@example.com', '0900000011', 'Biên Hòa, Đồng Nai',
     'Nữ', '2004-03-18', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c012', 'sv002', 'Trần Quốc Bảo',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'quocbao.sv002@example.com', '0900000012', 'Thủ Dầu Một, Bình Dương',
     'Nam', '2003-11-02', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c013', 'sv003', 'Lê Thu Hà',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'thuha.sv003@example.com', '0900000013', 'Nha Trang, Khánh Hòa',
     'Nữ', '2004-06-25', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c014', 'sv004', 'Phạm Văn Khoa',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'vankhoa.sv004@example.com', '0900000014', 'Quy Nhơn, Bình Định',
     'Nam', '2003-01-15', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c015', 'sv005', 'Hoàng Yến Nhi',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'yennhi.sv005@example.com', '0900000015', 'Mỹ Tho, Tiền Giang',
     'Nữ', '2005-09-09', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c016', 'sv006', 'Võ Thành Đạt',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'thanhdat.sv006@example.com', '0900000016', 'Cao Lãnh, Đồng Tháp',
     'Nam', '2004-12-07', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c017', 'sv007', 'Đặng Ngọc Lan',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'ngoclan.sv007@example.com', '0900000017', 'Bảo Lộc, Lâm Đồng',
     'Nữ', '2005-02-14', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c018', 'sv008', 'Bùi Gia Huy',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'giahuy.sv008@example.com', '0900000018', 'Vũng Tàu, Bà Rịa - Vũng Tàu',
     'Nam', '2004-08-30', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c019', 'sv009', 'Đỗ Khánh Linh',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'khanhlinh.sv009@example.com', '0900000019', 'Tây Ninh, Tây Ninh',
     'Nữ', '2003-10-11', 'STUDENT', TRUE, NOW()),
    ('0d2a21d8-5d8d-4bb6-8f14-4a74d4a2c020', 'sv010', 'Hồ Đức Long',
     '$2a$12$Fichs3WWKv8Afuob5WhGXu.Y2FRerLrsHCUkEdDMlkC/TyBpnateS',
     'duclong.sv010@example.com', '0900000020', 'Phan Thiết, Bình Thuận',
     'Nam', '2004-04-22', 'STUDENT', TRUE, NOW())
ON CONFLICT (username) DO NOTHING;

INSERT INTO students (user_id, student_code, status, faculty, course, room_number)
SELECT user_data.id, student_data.student_code, student_data.status,
       student_data.faculty, student_data.course, student_data.room_number
FROM (VALUES
    ('sv001', 'SV2026001', 'ACTIVE',   'Công nghệ thông tin', 'K20', 'A101'),
    ('sv002', 'SV2026002', 'ACTIVE',   'Kỹ thuật điện',       'K19', 'A102'),
    ('sv003', 'SV2026003', 'RESERVED', 'Quản trị kinh doanh', 'K20', NULL),
    ('sv004', 'SV2026004', 'ACTIVE',   'Cơ khí',              'K19', 'B201'),
    ('sv005', 'SV2026005', 'ACTIVE',   'Ngôn ngữ Anh',        'K21', 'A103'),
    ('sv006', 'SV2026006', 'ACTIVE',   'Công nghệ thông tin', 'K20', 'B202'),
    ('sv007', 'SV2026007', 'RESERVED', 'Kế toán',             'K21', NULL),
    ('sv008', 'SV2026008', 'ACTIVE',   'Logistics',           'K20', 'C301'),
    ('sv009', 'SV2026009', 'INACTIVE', 'Tài chính ngân hàng', 'K19', NULL),
    ('sv010', 'SV2026010', 'ACTIVE',   'Kỹ thuật xây dựng',   'K20', 'C302')
) AS student_data (username, student_code, status, faculty, course, room_number)
JOIN users user_data ON user_data.username = student_data.username
ON CONFLICT (user_id) DO NOTHING;
