package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportResult;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportRow;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thêm sinh viên mới: thêm thủ công từng người hoặc nhập danh sách FE đã đọc từ file Excel.
 * Khi nhập, dòng hợp lệ được tạo, dòng lỗi (sai định dạng, trùng mã/CCCD) bị bỏ qua và trả lý do.
 */
@Service
public class StudentEnrollmentService {
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final StudentAccountFactory accountFactory;
    private final Validator validator;
    private final AuditLogService auditLogService;
    private final CurrentUserService currentUserService;

    public StudentEnrollmentService(
            StudentRepository studentRepository,
            UserRepository userRepository,
            StudentAccountFactory accountFactory,
            Validator validator,
            AuditLogService auditLogService,
            CurrentUserService currentUserService) {
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.accountFactory = accountFactory;
        this.validator = validator;
        this.auditLogService = auditLogService;
        this.currentUserService = currentUserService;
    }

    @Transactional
    public StudentResponse create(StudentCreateRequest request) {
        StudentCreateRequest student = accountFactory.normalize(request);
        String violation = firstViolation(student);
        if (violation != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, violation);
        }
        DuplicateIndex existing = DuplicateIndex.load(List.of(student), studentRepository, userRepository);
        String duplicate = existing.reason(student);
        if (duplicate != null) {
            throw new ApiException(HttpStatus.CONFLICT, duplicate);
        }
        Student saved = studentRepository.save(accountFactory.create(student));
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.STUDENT_CATEGORY, "THEM_SINH_VIEN",
                "Thêm sinh viên", "STUDENT", saved.getId(), saved.getFullName(),
                null, Map.of("studentCode", saved.getStudentCode()),
                currentUserService.getCurrentUser(), Map.of());
        return StudentResponse.from(saved);
    }

    @Transactional
    public StudentImportResult importStudents(StudentImportRequest request) {
        List<StudentImportRow> rows = request.rows().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(StudentImportRow::rowNumber))
                .toList();
        List<StudentImportResult.RowError> errors = new ArrayList<>();
        List<StudentCreateRequest> accepted = new ArrayList<>();

        List<StudentCreateRequest> normalized = rows.stream()
                .map(row -> row.student() == null ? null : accountFactory.normalize(row.student()))
                .toList();
        DuplicateIndex existing = DuplicateIndex.load(
                normalized.stream().filter(Objects::nonNull).toList(), studentRepository, userRepository);
        Set<String> codesInFile = new HashSet<>();
        Set<String> cccdsInFile = new HashSet<>();

        for (int index = 0; index < rows.size(); index++) {
            int rowNumber = rows.get(index).rowNumber();
            StudentCreateRequest student = normalized.get(index);
            if (student == null) {
                errors.add(new StudentImportResult.RowError(rowNumber, null, "Dòng không có dữ liệu"));
                continue;
            }
            String reason = firstViolation(student);
            if (reason == null) {
                reason = existing.reason(student);
            }
            if (reason == null && !codesInFile.add(student.studentCode().toLowerCase(Locale.ROOT))) {
                reason = "Mã sinh viên bị lặp trong file";
            }
            if (reason == null && student.cccd() != null && !cccdsInFile.add(student.cccd())) {
                reason = "CCCD bị lặp trong file";
            }
            if (reason != null) {
                errors.add(new StudentImportResult.RowError(rowNumber, student.studentCode(), reason));
                continue;
            }
            accepted.add(student);
        }

        // Băm mật khẩu (BCrypt) tốn CPU nên dựng entity song song, sau đó lưu một lượt.
        List<Student> created = studentRepository.saveAll(accepted.parallelStream()
                .map(accountFactory::create)
                .toList());
        if (!created.isEmpty()) {
            auditLogService.recordSuccessAfterCommit(
                    AuditLogService.STUDENT_CATEGORY, "NHAP_DANH_SACH_SINH_VIEN",
                    "Nhập danh sách sinh viên từ file", "STUDENT", null, null,
                    null,
                    Map.of(
                            "created", created.size(),
                            "skipped", errors.size(),
                            "studentCodes", created.stream().map(Student::getStudentCode).toList()),
                    currentUserService.getCurrentUser(), Map.of());
        }
        return new StudentImportResult(rows.size(), created.size(), errors);
    }

    private String firstViolation(StudentCreateRequest student) {
        return validator.validate(student).stream()
                .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .orElse(null);
    }

    /** Mã sinh viên, tên đăng nhập và CCCD đã có trong DB, nạp một lần cho cả lô. */
    private record DuplicateIndex(Set<String> codes, Set<String> usernames, Set<String> cccds) {

        static DuplicateIndex load(
                List<StudentCreateRequest> students,
                StudentRepository studentRepository,
                UserRepository userRepository) {
            Set<String> codes = students.stream()
                    .map(StudentCreateRequest::studentCode)
                    .filter(Objects::nonNull)
                    .map(code -> code.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            Set<String> cccds = students.stream()
                    .map(StudentCreateRequest::cccd)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            return new DuplicateIndex(
                    codes.isEmpty() ? Set.of() : new HashSet<>(studentRepository.findExistingStudentCodes(codes)),
                    codes.isEmpty() ? Set.of() : new HashSet<>(userRepository.findExistingUsernames(codes)),
                    cccds.isEmpty() ? Set.of() : new HashSet<>(studentRepository.findExistingCccds(cccds)));
        }

        String reason(StudentCreateRequest student) {
            String code = student.studentCode().toLowerCase(Locale.ROOT);
            if (codes.contains(code)) {
                return "Mã sinh viên đã tồn tại";
            }
            if (usernames.contains(code)) {
                return "Tên đăng nhập (mã sinh viên) đã được tài khoản khác sử dụng";
            }
            if (student.cccd() != null && cccds.contains(student.cccd())) {
                return "CCCD đã thuộc về sinh viên khác";
            }
            return null;
        }
    }
}
