-- @statement-separator: EOF
-- Phân khu nam/nữ theo kỳ lưu trú. Chạy lại nhiều lần không lỗi.
--   * Mỗi dòng: giới tính riêng của một tầng trong một kỳ (gender null = kỳ đó tầng không phân khu).
--   * Tầng không có dòng của kỳ thì kỳ đó dùng giới tính mặc định (floors.gender).
--   * applied_at: thời điểm hệ thống chép giới tính của kỳ sang floors.gender khi kỳ bắt đầu.
CREATE TABLE IF NOT EXISTS stay_term_floor_genders (
    id            VARCHAR(36)  PRIMARY KEY,
    stay_term_id  VARCHAR(36)  NOT NULL REFERENCES stay_terms (id) ON DELETE CASCADE,
    floor_id      VARCHAR(36)  NOT NULL REFERENCES floors (id) ON DELETE CASCADE,
    gender        VARCHAR(10),
    applied_at    TIMESTAMP WITH TIME ZONE,
    created_by    VARCHAR(100),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uk_stay_term_floor_genders UNIQUE (stay_term_id, floor_id),
    CONSTRAINT stay_term_floor_genders_gender_check CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'))
);
CREATE INDEX IF NOT EXISTS idx_stay_term_floor_genders_floor ON stay_term_floor_genders (floor_id);
