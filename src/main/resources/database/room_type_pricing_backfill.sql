-- GIAI ĐOẠN 1: tạo loại và gán phòng. Chạy sau schema, trên DB đã sao lưu.
-- ID ổn định để chạy lại không sinh loại trùng. Khi mode bằng nhau chọn giá thấp hơn.
BEGIN;
WITH groups AS (
    SELECT capacity, has_bunk_beds, COALESCE(type,'') AS grade,
           mode() WITHIN GROUP (ORDER BY COALESCE(price,0)) AS price
    FROM rooms WHERE room_type_id IS NULL GROUP BY capacity,has_bunk_beds,COALESCE(type,'')
), mapped AS (
    SELECT *, md5(capacity::text || ':' || has_bunk_beds::text || ':' || grade) AS key FROM groups
)
INSERT INTO room_types(id,code,name,capacity,has_bunk_beds,monthly_price)
-- Tên luôn kèm sức chứa (và giường tầng) để hai nhóm cùng "type" cũ nhưng khác sức chứa không trùng tên.
SELECT key, 'LEGACY-' || left(key,20),
       left(CASE WHEN grade='' THEN 'Phòng ' ELSE grade || ' - ' END || capacity || ' người'
            || CASE WHEN has_bunk_beds THEN ' (giường tầng)' ELSE '' END,100),
       capacity,has_bunk_beds,price FROM mapped ON CONFLICT DO NOTHING;
UPDATE rooms r SET room_type_id=rt.id FROM room_types rt
WHERE r.room_type_id IS NULL AND rt.id=md5(r.capacity::text || ':' || r.has_bunk_beds::text || ':' || COALESCE(r.type,''));
COMMIT;

-- BÁO CÁO RÀ SOÁT: xuất kết quả này trước khi chạy script apply riêng.
SELECT r.id,r.code,r.price AS old_price,rt.code AS room_type,rt.monthly_price AS new_price
FROM rooms r JOIN room_types rt ON rt.id=r.room_type_id
WHERE r.price IS DISTINCT FROM rt.monthly_price ORDER BY r.code;
