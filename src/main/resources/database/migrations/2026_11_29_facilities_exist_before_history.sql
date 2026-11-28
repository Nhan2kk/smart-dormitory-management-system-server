-- Cơ sở vật chất phải tồn tại trước lịch sử lưu trú: báo cáo công suất phòng chỉ tính phòng có created_at
-- trước tháng thống kê, nên phòng tạo ngày 03/11/2026 làm các tháng có dữ liệu lịch sử (từ 08/2025) ra 0 phòng.
-- Chỉ dời created_at của tòa/tầng/phòng/giường/tài sản về 01/06/2025 khi đang muộn hơn hồ sơ lưu trú sớm nhất.
-- Chạy được nhiều lần: lần sau không còn dòng nào thỏa điều kiện.

UPDATE buildings SET created_at = '2025-06-01T08:00:00+07:00'
WHERE created_at > (SELECT min(effective_date) FROM residency_records);

UPDATE floors SET created_at = '2025-06-01T08:00:00+07:00'
WHERE created_at > (SELECT min(effective_date) FROM residency_records);

UPDATE rooms SET created_at = '2025-06-01T08:00:00+07:00'
WHERE created_at > (SELECT min(effective_date) FROM residency_records);

UPDATE beds SET created_at = '2025-06-01T08:00:00+07:00'
WHERE created_at > (SELECT min(effective_date) FROM residency_records);

UPDATE assets SET created_at = '2025-06-01T08:00:00+07:00'
WHERE created_at > (SELECT min(effective_date) FROM residency_records);
