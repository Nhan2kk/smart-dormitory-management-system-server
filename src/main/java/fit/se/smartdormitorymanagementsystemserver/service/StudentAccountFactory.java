package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Chuẩn hóa hồ sơ sinh viên mới và dựng entity kèm tài khoản đăng nhập.
 * Tên đăng nhập và mật khẩu ban đầu đều là mã sinh viên; sinh viên đổi mật khẩu sau lần đăng nhập đầu.
 */
@Component
public class StudentAccountFactory {
    private final PasswordEncoder passwordEncoder;

    /** Tạo bộ dựng tài khoản sinh viên. */
    public StudentAccountFactory(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    /** Cắt khoảng trắng, đổi chuỗi rỗng thành null, email chữ thường, mã sinh viên chữ hoa. */
    public StudentCreateRequest normalize(StudentCreateRequest request) {
        String code = clean(request.studentCode());
        String email = clean(request.email());
        String gender = clean(request.gender());
        return new StudentCreateRequest(
                code == null ? null : code.toUpperCase(Locale.ROOT),
                collapseSpaces(clean(request.fullName())),
                gender == null ? null : gender.toLowerCase(Locale.ROOT),
                request.dateOfBirth(),
                clean(request.cccd()),
                email == null ? null : email.toLowerCase(Locale.ROOT),
                clean(request.phone()),
                clean(request.address()),
                clean(request.faculty()),
                clean(request.major()),
                clean(request.className()),
                clean(request.course()),
                clean(request.notes()));
    }

    /** Entity mới từ hồ sơ đã chuẩn hóa và kiểm tra; băm mật khẩu ban đầu (tốn CPU, gọi song song khi nhập nhiều). */
    public Student create(StudentCreateRequest request) {
        Student student = new Student();
        student.setUsername(request.studentCode());
        student.setPasswordHash(passwordEncoder.encode(request.studentCode()));
        student.setStudentCode(request.studentCode());
        student.setFullName(request.fullName());
        student.setGender(request.gender());
        student.setBirthDate(request.dateOfBirth());
        student.setCccd(request.cccd());
        if (request.cccd() != null) {
            student.setDocumentType("Căn cước công dân");
        }
        student.setEmail(request.email());
        student.setPhone(request.phone());
        student.setAddress(request.address());
        student.setFaculty(request.faculty());
        student.setMajor(request.major());
        student.setClassName(request.className());
        student.setCourse(request.course());
        student.setNotes(request.notes());
        student.setStatus(StudentStatus.ACTIVE);
        student.setActive(true);
        return student;
    }

    /** Chuỗi đã cắt khoảng trắng; rỗng thì null. */
    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Gộp nhiều khoảng trắng liên tiếp thành một. */
    private static String collapseSpaces(String value) {
        return value == null ? null : value.replaceAll("\\s+", " ");
    }
}
