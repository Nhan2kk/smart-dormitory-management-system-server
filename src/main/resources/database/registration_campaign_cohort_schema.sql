-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Đợt đăng ký theo khóa (năm học nhập học) + chỉ tiêu theo tòa + phân khu tầng nam/nữ.
--   * floors.gender            : MALE | FEMALE | NULL (chưa phân khu → không giới hạn giới tính)
--   * registrations.cohort     : khóa mà đơn chiếm suất ("2026-2027" | "ALL"), snapshot lúc đăng ký
--   * registration_campaign_building_quotas : chỉ tiêu chỗ của đợt tại từng tòa
-- Đợt cũ: giữ nhóm "ALL" (mọi khóa); tòa đã chọn được chép sang bảng chỉ tiêu với quota = tổng chỉ tiêu đợt
-- (không giới hạn thêm theo tòa so với trước).

ALTER TABLE floors ADD COLUMN IF NOT EXISTS gender VARCHAR(10);
ALTER TABLE floors DROP CONSTRAINT IF EXISTS floors_gender_check;
ALTER TABLE floors ADD CONSTRAINT floors_gender_check CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'));

ALTER TABLE registrations ADD COLUMN IF NOT EXISTS cohort VARCHAR(30);
UPDATE registrations SET cohort = 'ALL' WHERE cohort IS NULL AND campaign_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS registration_campaign_building_quotas (
    id          VARCHAR(36) PRIMARY KEY,
    campaign_id VARCHAR(36) NOT NULL REFERENCES registration_campaigns (id),
    building_id VARCHAR(36) NOT NULL REFERENCES buildings (id),
    quota       INTEGER     NOT NULL,
    CONSTRAINT uk_campaign_building_quota UNIQUE (campaign_id, building_id)
);

INSERT INTO registration_campaign_building_quotas (id, campaign_id, building_id, quota)
SELECT gen_random_uuid()::text, link.campaign_id, link.building_id, campaign.total_quota
FROM registration_campaign_buildings link
JOIN registration_campaigns campaign ON campaign.id = link.campaign_id
ON CONFLICT (campaign_id, building_id) DO NOTHING;
