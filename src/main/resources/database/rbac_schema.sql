-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Access-control audit logs are intentionally stored in MongoDB, not PostgreSQL.
CREATE TABLE IF NOT EXISTS role_permissions (
    id VARCHAR(36) PRIMARY KEY,
    role VARCHAR(30) NOT NULL,
    permission_code VARCHAR(100) NOT NULL,
    granted_by VARCHAR(36) NOT NULL,
    granted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_role_permission UNIQUE (role, permission_code),
    CONSTRAINT ck_role_permissions_role CHECK (role IN ('ADMIN', 'EMPLOYEE', 'STUDENT'))
);

CREATE INDEX IF NOT EXISTS idx_role_permissions_role
    ON role_permissions (role);

CREATE TABLE IF NOT EXISTS user_permission_configurations (
    user_id VARCHAR(36) PRIMARY KEY,
    configured_by VARCHAR(36) NOT NULL,
    configured_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_user_permission_configuration_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS user_permissions (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    permission_code VARCHAR(100) NOT NULL,
    granted_by VARCHAR(36) NOT NULL,
    granted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_user_permission UNIQUE (user_id, permission_code),
    CONSTRAINT fk_user_permission_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_user_permissions_user
    ON user_permissions (user_id);

CREATE TABLE IF NOT EXISTS permission_configurations (
    id VARCHAR(50) PRIMARY KEY,
    initialized_at TIMESTAMP WITH TIME ZONE NOT NULL
);
