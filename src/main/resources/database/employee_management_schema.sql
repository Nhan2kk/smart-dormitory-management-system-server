ALTER TABLE employees ADD COLUMN IF NOT EXISTS hired_date DATE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMPTZ;
ALTER TABLE employees ADD COLUMN IF NOT EXISTS department VARCHAR(100);
CREATE INDEX IF NOT EXISTS idx_employees_status ON employees(status);
CREATE TABLE IF NOT EXISTS employee_buildings (
    employee_id VARCHAR(36) NOT NULL REFERENCES employees(user_id),
    building_id VARCHAR(36) NOT NULL REFERENCES buildings(id), PRIMARY KEY(employee_id,building_id)
);
CREATE SEQUENCE IF NOT EXISTS employee_code_seq START WITH 1 INCREMENT BY 1;
SELECT setval('employee_code_seq', GREATEST((SELECT last_value FROM employee_code_seq),
    COALESCE((SELECT max(substring(employee_code from 3)::bigint)+1 FROM employees WHERE employee_code ~ '^NV[0-9]+$'),1)),false);
-- Rà soát và sửa dữ liệu trùng trước khi tạo index.
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci ON users(lower(username));
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_ci ON users(lower(email)) WHERE email IS NOT NULL AND email<>'';
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_phone ON users(phone) WHERE phone IS NOT NULL AND phone<>'';
