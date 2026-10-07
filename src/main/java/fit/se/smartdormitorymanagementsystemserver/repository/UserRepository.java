package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByUsername(String username);

    Optional<User> findFirstByEmailIgnoreCaseAndActiveTrue(String email);

    boolean existsByUsername(String username);

    /** Tên đăng nhập đã được dùng (so không phân biệt hoa thường). */
    @org.springframework.data.jpa.repository.Query(
            "SELECT LOWER(u.username) FROM User u WHERE LOWER(u.username) IN :usernames")
    List<String> findExistingUsernames(
            @org.springframework.data.repository.query.Param("usernames") Collection<String> lowerCaseUsernames);

    List<User> findByIdInAndActiveTrue(Collection<String> ids);

    List<User> findByRoleInAndActiveTrue(Collection<UserRole> roles);

    List<User> findByRole(UserRole role);

    List<User> findByRoleIn(Collection<UserRole> roles);

    /** Tìm người nhận thông báo (tài khoản đang hoạt động) theo tên hoặc tên đăng nhập. */
    @org.springframework.data.jpa.repository.Query("""
        SELECT u FROM User u
        WHERE u.active = true AND u.deletedAt IS NULL AND u.role IN :roles
          AND (:keyword = '' OR LOWER(u.fullName) LIKE CONCAT('%', :keyword, '%')
               OR LOWER(u.username) LIKE CONCAT('%', :keyword, '%'))
        ORDER BY u.fullName ASC
    """)
    List<User> searchActiveByRoles(
            @org.springframework.data.repository.query.Param("roles") Collection<UserRole> roles,
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            org.springframework.data.domain.Pageable pageable);

    long countByRoleAndActiveTrue(UserRole role);
}
