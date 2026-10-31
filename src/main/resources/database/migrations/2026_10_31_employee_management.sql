-- Cấu trúc bắt buộc cho quản lý nhân viên. Chạy được nhiều lần; không đụng dữ liệu nghiệp vụ.
-- Các unique index phát hiện dữ liệu trùng vẫn nằm trong employee_management_schema.sql (chạy tay sau rà soát).
ALTER TABLE employees ADD COLUMN IF NOT EXISTS hired_date DATE;
ALTER TABLE employees ADD COLUMN IF NOT EXISTS department VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX IF NOT EXISTS idx_employees_status ON employees(status);
CREATE TABLE IF NOT EXISTS employee_buildings (
    employee_id VARCHAR(36) NOT NULL REFERENCES employees(user_id),
    building_id VARCHAR(36) NOT NULL REFERENCES buildings(id),
    PRIMARY KEY (employee_id, building_id)
);
CREATE INDEX IF NOT EXISTS idx_employee_buildings_building ON employee_buildings(building_id);
-- EmployeeService bỏ qua mã NV đã tồn tại nên sequence mới không cần căn theo dữ liệu cũ.
CREATE SEQUENCE IF NOT EXISTS employee_code_seq START WITH 1 INCREMENT BY 1;
