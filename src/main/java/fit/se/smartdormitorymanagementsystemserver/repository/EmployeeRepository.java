package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu nhân viên (PostgreSQL). */
public interface EmployeeRepository extends JpaRepository<Employee, String>, JpaSpecificationExecutor<Employee> {
    /** Có bản ghi nào theo employeeCode. */
    boolean existsByEmployeeCode(String code);

    /** Nhân viên theo mã (không phân biệt hoa thường). */
    Optional<Employee> findByEmployeeCodeIgnoreCase(String code);

    /** Đếm bản ghi theo role và active = true và deletedAt là null. */
    long countByRoleAndActiveTrueAndDeletedAtIsNull(UserRole role);

    /** Khóa hồ sơ nhân viên chưa bị xóa mềm trước khi cập nhật. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.id = :id and e.deletedAt is null")
    Optional<Employee> findLocked(@Param("id") String id);
}
