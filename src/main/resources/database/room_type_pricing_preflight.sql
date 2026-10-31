-- Chỉ đọc; chạy trước migration trên DB bản sao để xuất kết quả rà soát.
SELECT lower(username) AS username, count(*) FROM users GROUP BY lower(username) HAVING count(*)>1;
SELECT lower(email) AS email, count(*) FROM users WHERE email IS NOT NULL AND email<>'' GROUP BY lower(email) HAVING count(*)>1;
SELECT phone, count(*) FROM users WHERE phone IS NOT NULL AND phone<>'' GROUP BY phone HAVING count(*)>1;
SELECT lower(code) AS room_code, count(*) FROM rooms GROUP BY lower(code) HAVING count(*)>1;
SELECT lower(code) AS asset_code, count(*) FROM assets GROUP BY lower(code) HAVING count(*)>1;
SELECT id,code,capacity,has_bunk_beds,price FROM rooms WHERE capacity NOT BETWEEN 1 AND 100 OR price<0;
SELECT r.id,r.code,r.building_id,f.building_id AS floor_building_id
FROM rooms r JOIN floors f ON f.id=r.floor_id WHERE r.building_id IS DISTINCT FROM f.building_id;
-- Thiếu snapshot cần rà hồ sơ gốc; không backfill giá lịch sử bằng giá hiện tại.
SELECT id,room_id,status,monthly_price FROM registrations WHERE monthly_price IS NULL;
SELECT id,status,acknowledged_price_difference FROM room_transfer_requests
WHERE old_monthly_price IS NULL OR new_monthly_price IS NULL;
