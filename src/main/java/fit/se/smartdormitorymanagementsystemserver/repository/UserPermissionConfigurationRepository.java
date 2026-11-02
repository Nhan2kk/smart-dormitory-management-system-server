package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.UserPermissionConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu cấu hình quyền riêng của tài khoản (PostgreSQL). */
public interface UserPermissionConfigurationRepository
        extends JpaRepository<UserPermissionConfiguration, String> {}
