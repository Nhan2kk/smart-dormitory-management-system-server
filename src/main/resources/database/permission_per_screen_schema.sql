-- PostgreSQL migration: tách mã quyền để mỗi màn hình quản trị có cụm quyền riêng.
-- Chạy tay MỘT lần trước khi deploy bản server mới (server không tự chạy file này).
-- Không ai mất quyền: ai đang có quyền cũ được cấp đủ các quyền mới tương ứng.
-- Idempotent: chạy lại an toàn (ON CONFLICT DO NOTHING, xóa mã cũ không còn dùng).

BEGIN;

-- Bảng ánh xạ mã cũ → mã mới. Mã cũ vẫn còn dùng (iot.*, ai.xem, hoa_don.*, nhat_ky_he_thong.xem)
-- thì giữ nguyên và chỉ cấp thêm mã mới.
CREATE TEMP TABLE permission_split (old_code VARCHAR(100), new_code VARCHAR(100)) ON COMMIT DROP;
INSERT INTO permission_split (old_code, new_code) VALUES
    ('co_so_vat_chat.xem', 'toa_nha.xem'),
    ('co_so_vat_chat.xem', 'tang.xem'),
    ('co_so_vat_chat.xem', 'phong.xem'),
    ('co_so_vat_chat.quan_ly', 'toa_nha.quan_ly'),
    ('co_so_vat_chat.quan_ly', 'tang.quan_ly'),
    ('co_so_vat_chat.quan_ly', 'phong.quan_ly'),
    ('iot.xem', 'thong_tin_dien_nuoc.xem'),
    ('iot.xem', 'model_ai.xem'),
    ('ai.xem', 'model_ai.xem'),
    ('iot.quan_ly', 'model_ai.huan_luyen'),
    ('iot.quan_ly', 'ai.xu_ly'),
    ('iot.quan_ly', 'hoa_don_dien_nuoc.xem'),
    ('iot.quan_ly', 'hoa_don_dien_nuoc.quan_ly'),
    ('hoa_don.quan_ly', 'hoa_don_dien_nuoc.xem'),
    ('hoa_don.quan_ly', 'hoa_don_dien_nuoc.quan_ly'),
    ('nhat_ky_he_thong.xem', 'nhat_ky_hoan_tien.xem'),
    ('dot_dang_ky.quan_ly', 'dot_dang_ky.xem'),
    ('bao_cao.xem', 'bao_cao_phong.xem'),
    ('bao_cao.xem', 'bao_cao_cong_suat.xem'),
    ('bao_cao.xem', 'bao_cao_dien_nuoc.xem'),
    ('bao_cao.xem', 'bao_cao_cong_no.xem'),
    ('bao_cao.xem', 'bao_cao_doanh_thu.xem'),
    ('bao_cao.xuat_du_lieu', 'bao_cao_phong.xuat_du_lieu'),
    ('bao_cao.xuat_du_lieu', 'bao_cao_cong_suat.xuat_du_lieu'),
    ('bao_cao.xuat_du_lieu', 'bao_cao_dien_nuoc.xuat_du_lieu'),
    ('bao_cao.xuat_du_lieu', 'bao_cao_cong_no.xuat_du_lieu'),
    ('bao_cao.xuat_du_lieu', 'bao_cao_doanh_thu.xuat_du_lieu');

-- 1. Quyền theo vai trò: giữ người cấp, bộ cấu hình và thời điểm cấp của quyền gốc.
INSERT INTO role_permissions (id, role, permission_code, granted_by, granted_by_user_id, configuration_id, granted_at)
SELECT gen_random_uuid()::text, rp.role, s.new_code, rp.granted_by, rp.granted_by_user_id, rp.configuration_id, rp.granted_at
FROM role_permissions rp
JOIN permission_split s ON s.old_code = rp.permission_code
ON CONFLICT (role, permission_code) DO NOTHING;

-- Sinh viên chỉ được gán quyền xem phòng (không có màn tòa/tầng).
DELETE FROM role_permissions WHERE role = 'STUDENT' AND permission_code IN ('toa_nha.xem', 'tang.xem');

-- 2. Quyền riêng của từng người.
INSERT INTO user_permissions (id, user_id, permission_code, granted_by, granted_at)
SELECT gen_random_uuid()::text, up.user_id, s.new_code, up.granted_by, up.granted_at
FROM user_permissions up
JOIN permission_split s ON s.old_code = up.permission_code
ON CONFLICT (user_id, permission_code) DO NOTHING;

-- 3. Bỏ các mã cũ không còn dùng.
DELETE FROM role_permissions
WHERE permission_code IN ('co_so_vat_chat.xem', 'co_so_vat_chat.quan_ly', 'bao_cao.xem', 'bao_cao.xuat_du_lieu');
DELETE FROM user_permissions
WHERE permission_code IN ('co_so_vat_chat.xem', 'co_so_vat_chat.quan_ly', 'bao_cao.xem', 'bao_cao.xuat_du_lieu');

COMMIT;
