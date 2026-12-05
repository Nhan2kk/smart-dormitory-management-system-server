-- @statement-separator: EOF
-- Kỳ lưu trú theo năm học/học kỳ (một kỳ có nhiều đợt đăng ký). Chạy lại nhiều lần không lỗi.
--   * Tạo bảng stay_terms và cột registration_campaigns.stay_term_id.
--   * Đợt chưa gắn kỳ: gom các đợt có khoảng ở chồng nhau thành một kỳ (ngày đầu kỳ = ngày bắt đầu ở sớm nhất, ngày
--     cuối kỳ = ngày kết thúc ở muộn nhất), suy ra năm học và loại kỳ; ngày bắt đầu ở riêng của từng đợt giữ nguyên
--     (vd đợt tân sinh viên ở từ 15/08). Đã có kỳ giao với nhóm thì gắn vào kỳ đó.
DO $stay_terms$
DECLARE
  grp record;
  term_id varchar(36);
  first_year int;
  kind varchar(20);
  academic varchar(9);
  term_code varchar(30);
BEGIN
  CREATE TABLE IF NOT EXISTS stay_terms (
      id            VARCHAR(36)  PRIMARY KEY,
      code          VARCHAR(30)  NOT NULL UNIQUE,
      name          VARCHAR(255) NOT NULL,
      academic_year VARCHAR(9)   NOT NULL,
      term_type     VARCHAR(20)  NOT NULL,
      start_date    DATE         NOT NULL,
      end_date      DATE         NOT NULL,
      description   TEXT,
      created_by    VARCHAR(100),
      version       BIGINT       NOT NULL DEFAULT 0,
      created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
      updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
      CONSTRAINT uk_stay_terms_year_type UNIQUE (academic_year, term_type),
      CONSTRAINT stay_terms_dates_check CHECK (end_date > start_date),
      CONSTRAINT stay_terms_type_check CHECK (term_type IN ('FULL_YEAR', 'SEMESTER_1', 'SEMESTER_2', 'SUMMER'))
  );
  ALTER TABLE registration_campaigns ADD COLUMN IF NOT EXISTS stay_term_id VARCHAR(36);
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_registration_campaigns_stay_term') THEN
    ALTER TABLE registration_campaigns ADD CONSTRAINT fk_registration_campaigns_stay_term
        FOREIGN KEY (stay_term_id) REFERENCES stay_terms (id);
  END IF;
  CREATE INDEX IF NOT EXISTS idx_registration_campaigns_stay_term ON registration_campaigns (stay_term_id);

  FOR grp IN
      WITH c AS (
          SELECT id, stay_start_date AS s, stay_end_date AS e FROM registration_campaigns
           WHERE stay_term_id IS NULL AND stay_start_date IS NOT NULL AND stay_end_date IS NOT NULL),
      m AS (
          SELECT c.*, max(e) OVER (ORDER BY s, e ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) AS prev_end FROM c),
      g AS (
          SELECT m.*, sum(CASE WHEN prev_end IS NULL OR s > prev_end THEN 1 ELSE 0 END) OVER (ORDER BY s, e) AS n
            FROM m)
      SELECT n, min(s) AS gs, max(e) AS ge, array_agg(id) AS ids FROM g GROUP BY n ORDER BY min(s)
  LOOP
    SELECT id INTO term_id FROM stay_terms WHERE start_date <= grp.ge AND end_date >= grp.gs
     ORDER BY start_date LIMIT 1;
    IF term_id IS NULL THEN
      first_year := CASE WHEN extract(month FROM grp.gs) >= 8 THEN extract(year FROM grp.gs)::int
                         ELSE extract(year FROM grp.gs)::int - 1 END;
      academic := first_year || '-' || (first_year + 1);
      kind := CASE
          WHEN extract(month FROM grp.gs) IN (6, 7) THEN 'SUMMER'
          WHEN (grp.ge - grp.gs) >= 200 THEN 'FULL_YEAR'
          WHEN extract(month FROM grp.gs) >= 8 THEN 'SEMESTER_1'
          ELSE 'SEMESTER_2' END;
      term_code := 'KLT-' || academic || '-' || CASE kind WHEN 'FULL_YEAR' THEN 'CN' WHEN 'SUMMER' THEN 'HE'
                                                  WHEN 'SEMESTER_1' THEN 'HK1' ELSE 'HK2' END;
      IF EXISTS (SELECT 1 FROM stay_terms WHERE code = term_code) THEN
        RAISE NOTICE 'Bỏ qua gom kỳ % – %: đã có kỳ mã %', grp.gs, grp.ge, term_code;
        CONTINUE;
      END IF;
      term_id := md5('stay-term|' || term_code)::uuid::varchar;
      INSERT INTO stay_terms (id, code, name, academic_year, term_type, start_date, end_date, created_by)
      VALUES (term_id, term_code,
              CASE kind WHEN 'FULL_YEAR' THEN 'Năm học ' || academic
                        WHEN 'SUMMER' THEN 'Học kỳ hè ' || (first_year + 1)
                        WHEN 'SEMESTER_1' THEN 'Học kỳ 1 năm học ' || academic
                        ELSE 'Học kỳ 2 năm học ' || academic END,
              academic, kind, grp.gs, grp.ge, 'system');
    END IF;
    UPDATE registration_campaigns SET stay_term_id = term_id WHERE id = ANY (grp.ids);
  END LOOP;
END
$stay_terms$;
