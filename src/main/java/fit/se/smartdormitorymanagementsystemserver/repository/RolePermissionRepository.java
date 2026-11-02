package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu quyền của vai trò (PostgreSQL). */
public interface RolePermissionRepository extends JpaRepository<RolePermission, String> {
    /** Các bản ghi theo role. */
    List<RolePermission> findByRole(UserRole role);

    /** Đếm bản ghi theo role. */
    long countByRole(UserRole role);

    /** Xóa các bản ghi theo role. */
    void deleteByRole(UserRole role);
}
