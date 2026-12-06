package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu tài khoản người dùng (PostgreSQL). */
public interface UserRepository extends JpaRepository<User, String> {
    /** Bản ghi theo username. */
    Optional<User> findByUsername(String username);

    /** Bản ghi đầu tiên theo email (không phân biệt hoa thường) và active = true. */
    Optional<User> findFirstByEmailIgnoreCaseAndActiveTrue(String email);

    /** Có bản ghi nào theo username. */
    boolean existsByUsername(String username);

    /** Có bản ghi nào theo username (không phân biệt hoa thường). */
    boolean existsByUsernameIgnoreCase(String username);

    /** Có bản ghi nào theo email (không phân biệt hoa thường) và id khác. */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, String id);

    /** Có bản ghi nào theo phone và id khác. */
    boolean existsByPhoneAndIdNot(String phone, String id);

    /** Khóa mọi quản trị viên đang hoạt động để kiểm tra "còn ít nhất một admin" không bị tranh chấp. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT u FROM User u
        WHERE u.role = fit.se.smartdormitorymanagementsystemserver.enums.UserRole.ADMIN
          AND u.active = true AND u.deletedAt IS NULL
        ORDER BY u.id
    /** Khóa ghi các tài khoản quản trị đang hoạt động (đảm bảo luôn còn ít nhất một quản trị). */
    """)
    List<User> lockActiveAdmins();

    /** Tên đăng nhập đã được dùng (so không phân biệt hoa thường). */
    @Query(
            "SELECT LOWER(u.username) FROM User u WHERE LOWER(u.username) IN :usernames")
    List<String> findExistingUsernames(
            @Param("usernames") Collection<String> lowerCaseUsernames);

    /** Các bản ghi theo id thuộc danh sách và active = true. */
    List<User> findByIdInAndActiveTrue(Collection<String> ids);

    /** Các bản ghi theo role thuộc danh sách và active = true. */
    List<User> findByRoleInAndActiveTrue(Collection<UserRole> roles);

    /** Các bản ghi theo role. */
    List<User> findByRole(UserRole role);

    /** Các bản ghi theo role thuộc danh sách. */
    List<User> findByRoleIn(Collection<UserRole> roles);

    /** Tìm người nhận thông báo (tài khoản đang hoạt động) theo tên hoặc tên đăng nhập. */
    @Query("""
        SELECT u FROM User u
        WHERE u.active = true AND u.deletedAt IS NULL AND u.role IN :roles
          AND (:keyword = '' OR LOWER(u.fullName) LIKE CONCAT('%', :keyword, '%')
               OR LOWER(u.username) LIKE CONCAT('%', :keyword, '%'))
        ORDER BY u.fullName ASC
    /** Tài khoản đang hoạt động thuộc các vai trò cho trước, lọc theo họ tên/tên đăng nhập, sắp theo họ tên. */
    """)
    List<User> searchActiveByRoles(
            @Param("roles") Collection<UserRole> roles,
            @Param("keyword") String keyword,
            Pageable pageable);

    /** Tài khoản đang hoạt động có sinh nhật vào ngày/tháng cho trước. */
    @Query("""
        SELECT u FROM User u
        WHERE u.active = true AND u.deletedAt IS NULL AND u.birthDate IS NOT NULL
          AND EXTRACT(MONTH FROM u.birthDate) = :month
          AND EXTRACT(DAY FROM u.birthDate) = :day
        """)
    List<User> findActiveByBirthday(@Param("month") int month, @Param("day") int day);

    /** Đếm bản ghi theo role và active = true. */
    long countByRoleAndActiveTrue(UserRole role);
}
