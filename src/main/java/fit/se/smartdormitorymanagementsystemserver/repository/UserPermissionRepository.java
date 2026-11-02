package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.UserPermission;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu quyền riêng của tài khoản (PostgreSQL). */
public interface UserPermissionRepository extends JpaRepository<UserPermission, String> {
    /** Các bản ghi theo user.id. */
    List<UserPermission> findByUser_Id(String userId);

    /** Xóa các bản ghi theo user.id. */
    void deleteByUser_Id(String userId);
}
