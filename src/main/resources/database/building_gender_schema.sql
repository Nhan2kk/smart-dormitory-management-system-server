-- Giới tính cấp tòa: tòa chỉ dành cho nam/nữ (áp cho mọi tầng + mặc định cho tầng tạo mới); NULL = phân khu theo
-- từng tầng (floors.gender). Chạy được nhiều lần (PostgreSQL).

ALTER TABLE buildings ADD COLUMN IF NOT EXISTS gender VARCHAR(10);

ALTER TABLE buildings DROP CONSTRAINT IF EXISTS buildings_gender_check;
ALTER TABLE buildings
    ADD CONSTRAINT buildings_gender_check CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'));

-- Tòa mà mọi tầng đã cùng một phân khu → ghi luôn giới tính cấp tòa cho khớp.
UPDATE buildings b
SET gender = g.gender
FROM (
    SELECT building_id, MIN(gender) AS gender
    FROM floors
    GROUP BY building_id
    HAVING COUNT(*) > 0
       AND COUNT(gender) = COUNT(*)
       AND COUNT(DISTINCT gender) = 1
) g
WHERE g.building_id = b.id
  AND b.gender IS NULL;
