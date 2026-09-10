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

/** Resolves the currently authenticated user from the security context. Không có sẵn helper này
 * trong codebase gốc (JwtAuthenticationFilter chỉ set username làm Authentication.name), nên các
 * luồng tự phục vụ của sinh viên (đăng ký, nhận phòng, các loại yêu cầu) dùng chung service này để
 * lấy studentId/role thay vì lặp lại logic tra cứu ở từng service. */
@Service
public class CurrentUserService {
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;

    public CurrentUserService(UserRepository userRepository, StudentRepository studentRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
    }

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập");
        }
        return userRepository
                .findByUsername(authentication.getName())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Không tìm thấy người dùng"));
    }

    public Student getCurrentStudent() {
        User user = getCurrentUser();
        requireRole(user, UserRole.STUDENT);
        return studentRepository
                .findById(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ sinh viên"));
    }

    public String getCurrentUserId() {
        return getCurrentUser().getId();
    }

    public void requireStudent() {
        requireRole(getCurrentUser(), UserRole.STUDENT);
    }

    public void requireStaff() {
        User user = getCurrentUser();
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ nhân viên/quản trị viên mới có quyền thực hiện thao tác này");
        }
    }

    private void requireRole(User user, UserRole role) {
        if (user.getRole() != role) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ sinh viên mới có quyền thực hiện thao tác này");
        }
    }
}
