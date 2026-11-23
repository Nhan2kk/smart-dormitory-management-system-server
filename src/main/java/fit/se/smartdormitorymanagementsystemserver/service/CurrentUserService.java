package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Resolves the currently authenticated user from the security context. */
@Service
public class CurrentUserService {
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;

    /** Tạo dịch vụ lấy người dùng đang đăng nhập. */
    public CurrentUserService(UserRepository userRepository, StudentRepository studentRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
    }

    /** Tài khoản đang đăng nhập còn hoạt động; chưa đăng nhập thì 401. */
    public User requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập");
        }

        return userRepository
                .findByUsername(authentication.getName())
                .filter(User::isActive)
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() ->
                        new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không còn hiệu lực"));
    }

    /** Tài khoản đang đăng nhập. */
    public User getCurrentUser() {
        return requireCurrentUser();
    }

    /** Hồ sơ sinh viên của người đang đăng nhập; không phải sinh viên thì 403. */
    public Student getCurrentStudent() {
        User user = requireCurrentUser();
        requireRole(user, UserRole.STUDENT);
        return studentRepository
                .findById(user.getId())
                .orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ sinh viên"));
    }

    /** Id tài khoản đang đăng nhập. */
    public String getCurrentUserId() {
        return requireCurrentUser().getId();
    }

    /** Báo lỗi 403 nếu người dùng không phải sinh viên. */
    public void requireStudent() {
        requireRole(requireCurrentUser(), UserRole.STUDENT);
    }

    /** Báo lỗi 403 nếu người dùng không phải quản trị viên hoặc nhân viên. */
    public void requireStaff() {
        User user = requireCurrentUser();
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Chỉ nhân viên/quản trị viên mới có quyền thực hiện thao tác này");
        }
    }

    /**
     * Chủ sở hữu được xem; nhân viên/quản trị viên được xem mọi bản ghi. Sinh viên không phải chủ nhận 404 với cùng
     * thông báo như khi mã không tồn tại (không lộ việc mã có tồn tại).
     */
    public void requireOwnerOrStaff(User user, String ownerId, String notFoundMessage) {
        if (user.getId().equals(ownerId)) {
            return;
        }
        if (user.getRole() == UserRole.STUDENT) {
            throw new ApiException(HttpStatus.NOT_FOUND, notFoundMessage);
        }
        requireStaff();
    }

    /** Báo lỗi 403 nếu vai trò không đúng. */
    private void requireRole(User user, UserRole role) {
        if (user.getRole() != role) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Chỉ sinh viên mới có quyền thực hiện thao tác này");
        }
    }
}
