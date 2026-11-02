package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.PermissionConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu cấu hình quyền (PostgreSQL). */
public interface PermissionConfigurationRepository
        extends JpaRepository<PermissionConfiguration, String> {}
