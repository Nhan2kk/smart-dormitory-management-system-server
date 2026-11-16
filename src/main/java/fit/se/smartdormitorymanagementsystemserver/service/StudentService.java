package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentExportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentFilterOptionsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportResult;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportRow;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentStatisticsResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentEmergencyContactRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý sinh viên: tra cứu, thống kê, tạo và nhập hàng loạt. */
@Service
public class StudentService {
    /** Giới hạn số dòng một file xuất để tránh dựng workbook quá lớn trong bộ nhớ. */
    private static final int MAX_EXPORT_ROWS = 20_000;

    private final StudentRepository studentRepository;
    private final StudentEmergencyContactRepository emergencyContactRepository;
    private final StudentResidencyResolver residencyResolver;

    private final UserRepository userRepository;
    private final StudentAccountFactory accountFactory;
    private final Validator validator;
    private final AuditLogService auditLogService;
    private final CurrentUserService currentUserService;

    /** Tạo dịch vụ sinh viên. */
    public StudentService(
            StudentRepository studentRepository,
            StudentEmergencyContactRepository emergencyContactRepository,
            StudentResidencyResolver residencyResolver, UserRepository userRepository,
            StudentAccountFactory accountFactory, Validator validator,
            AuditLogService auditLogService, CurrentUserService currentUserService) {
        this.studentRepository = studentRepository;
        this.emergencyContactRepository = emergencyContactRepository;
        this.residencyResolver = residencyResolver;
        this.userRepository = userRepository;
        this.accountFactory = accountFactory;
        this.validator = validator;
        this.auditLogService = auditLogService;
        this.currentUserService = currentUserService;
    }

    /** Danh sách sinh viên theo từ khóa, trạng thái, phòng. */
    @Transactional(readOnly = true)
    public PageResponse<StudentResponse> getStudents(
            int page, int size, String keyword, String statusValue, String roomNumber) {
        return getStudents(page, size, keyword, statusValue, null, null, roomNumber, null);
    }

    /** Danh sách sinh viên theo từ khóa, trạng thái, khoa, khóa, phòng, trạng thái lưu trú. */
    @Transactional(readOnly = true)
    public PageResponse<StudentResponse> getStudents(
            int page,
            int size,
            String keyword,
            String statusValue,
            String faculty,
            String course,
            String roomNumber,
            String residencyStatus) {
        return getStudents(page, size, keyword, statusValue, faculty, course, roomNumber, residencyStatus, null, null);
    }

    /** Danh sách sinh viên theo mọi bộ lọc, có sắp xếp; kèm trạng thái lưu trú. */
    @Transactional(readOnly = true)
    public PageResponse<StudentResponse> getStudents(
            int page,
            int size,
            String keyword,
            String statusValue,
            String faculty,
            String course,
            String roomNumber,
            String residencyStatus,
            String sortBy,
            String sortDirection) {
        validatePage(page, size);
        String normalizedKeyword = normalizeKeyword(keyword);
        String normalizedFaculty = normalizeKeyword(faculty);
        String normalizedCourse = normalizeKeyword(course);
        String normalizedRoomNumber = normalizeKeyword(roomNumber);
        StudentStatus status = parseStatus(statusValue);
        var pageable = PageRequest.of(page, size, resolveSort(sortBy, sortDirection));
        Page<Student> students = studentRepository.findAll(
                buildSpecification(
                        normalizedKeyword, normalizedFaculty, normalizedCourse, status, normalizedRoomNumber,
                        residencyStatus),
                pageable);
        Map<String, String> residency = residencyResolver.resolve(students.getContent());
        // Danh sách trả đủ thông tin (kể cả người liên hệ khẩn cấp) — nạp 1 lần cho cả trang để tránh N+1.
        Map<String, List<StudentEmergencyContact>> contactsByStudent = emergencyContactRepository
                .findAllByStudent_IdInOrderByCreatedAtAsc(
                        students.getContent().stream().map(Student::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(contact -> contact.getStudent().getId()));
        return PageResponse.from(students.map(
                student -> StudentResponse.from(
                        student,
                        contactsByStudent.getOrDefault(student.getId(), List.of()),
                        residency.get(student.getId()))));
    }

    /** Toàn bộ sinh viên khớp bộ lọc của màn danh sách, dùng để xuất Excel (không phân trang). */
    @Transactional(readOnly = true)
    public List<StudentResponse> findAllForExport(StudentExportRequest request) {
        var pageable = PageRequest.of(
                0, MAX_EXPORT_ROWS, resolveSort(request.sortBy(), request.sortDirection()));
        List<Student> students = studentRepository.findAll(
                        buildSpecification(
                                normalizeKeyword(request.keyword()),
                                normalizeKeyword(request.faculty()),
                                normalizeKeyword(request.course()),
                                null,
                                normalizeKeyword(request.roomNumber()),
                                request.residencyStatus()),
                        pageable)
                .getContent();
        Map<String, String> residency = residencyResolver.resolve(students);
        return students.stream()
                .map(student -> StudentResponse.from(student, List.of(), residency.get(student.getId())))
                .toList();
    }

    /** Toàn bộ khoa (A→Z theo tiếng Việt) và khóa (mới nhất trước) đang có trong hồ sơ sinh viên. */
    @Transactional(readOnly = true)
    public StudentFilterOptionsResponse getFilterOptions() {
        java.text.Collator vietnamese = java.text.Collator.getInstance(Locale.forLanguageTag("vi"));
        List<String> faculties = studentRepository.findDistinctFaculties().stream()
                .distinct()
                .sorted(vietnamese)
                .toList();
        List<String> courses = studentRepository.findDistinctCourses().stream()
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        return new StudentFilterOptionsResponse(faculties, courses);
    }

    /** Số sinh viên theo trạng thái. */
    @Transactional(readOnly = true)
    public StudentStatisticsResponse getStudentStatistics() {
        List<Student> students = studentRepository.findAll();
        long totalStudents = students.size();
        long maleCount = students.stream()
                .filter(student -> "male".equals(StudentResponse.from(student).gender()))
                .count();
        long femaleCount = students.stream()
                .filter(student -> "female".equals(StudentResponse.from(student).gender()))
                .count();
        Map<String, Long> residencyCounts = new LinkedHashMap<>();
        for (String residencyStatus : StudentResidencyResolver.ALL) {
            residencyCounts.put(residencyStatus, studentRepository.count(residencyResolver.filter(residencyStatus)));
        }
        return new StudentStatisticsResponse(totalStudents, maleCount, femaleCount, residencyCounts);
    }

    /** Chi tiết sinh viên; không thấy thì 404. */
    @Transactional(readOnly = true)
    public StudentResponse getStudentById(String id) {
        Student student = studentRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sinh viên"));
        return toDetailResponse(student);
    }

    /** Hồ sơ sinh viên theo tên đăng nhập. */
    @Transactional(readOnly = true)
    public StudentResponse getCurrentStudent(String username) {
        Student student = studentRepository
                .findByUsername(username)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Tài khoản hiện tại không có hồ sơ sinh viên"));
        return toDetailResponse(student);
    }

    /** Sinh viên kèm trạng thái lưu trú. */
    private StudentResponse toDetailResponse(Student student) {
        return StudentResponse.from(
                student,
                emergencyContactRepository.findAllByStudent_IdOrderByCreatedAtAsc(student.getId()),
                residencyResolver.resolve(student));
    }

    /** Điều kiện tìm sinh viên theo các bộ lọc. */
    private Specification<Student> buildSpecification(
            String keyword,
            String faculty,
            String course,
            StudentStatus status,
            String roomNumber,
            String residencyStatus) {
        Specification<Student> specification =
                (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();

        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, criteriaBuilder) -> criteriaBuilder.or(
                    criteriaBuilder.like(
                            criteriaBuilder.lower(root.<String>get("studentCode")), pattern),
                    criteriaBuilder.like(
                            criteriaBuilder.lower(root.<String>get("fullName")), pattern),
                    criteriaBuilder.like(
                            criteriaBuilder.lower(root.<String>get("email")), pattern)));
        }
        if (faculty != null) {
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(
                            criteriaBuilder.lower(root.<String>get("faculty")),
                            faculty.toLowerCase(Locale.ROOT)));
        }
        if (course != null) {
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(
                            criteriaBuilder.lower(root.<String>get("course")),
                            course.toLowerCase(Locale.ROOT)));
        }
        if (status != null) {
            specification = specification.and(
                    (root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("status"), status));
        }
        if (roomNumber != null) {
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(root.get("roomNumber"), roomNumber));
        }
        Specification<Student> residency = residencyResolver.filter(residencyStatus);
        if (residency != null) {
            specification = specification.and(residency);
        }
        return specification;
    }

    /** Từ khóa đã cắt khoảng trắng; rỗng thì null. */
    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim();
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private StudentStatus parseStatus(String status) {
        if (status == null || status.isBlank() || status.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return StudentStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái sinh viên không hợp lệ");
        }
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 500) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 500");
        }
    }

    /** Sắp xếp theo trường cho phép; mặc định mới nhất trước. */
    private Sort resolveSort(String sortBy, String sortDirection) {
        if (sortBy == null || sortBy.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"));
        }
        Set<String> allowed = Set.of(
                "studentCode", "fullName", "gender", "faculty", "course", "roomNumber", "dateOfBirth", "status");
        if (!allowed.contains(sortBy)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        }
        if (sortDirection == null ||
                (!sortDirection.equalsIgnoreCase("asc") && !sortDirection.equalsIgnoreCase("desc"))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
        Sort.Direction direction = Sort.Direction.fromString(sortDirection);
        String entityField = sortBy.equals("dateOfBirth") ? "birthDate" : sortBy;
        return Sort.by(direction, entityField).and(Sort.by("id"));
    }

    /** Tạo sinh viên và tài khoản (mã, tên đăng nhập, CCCD không trùng). */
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

    /** Nhập nhiều sinh viên: dòng hợp lệ được tạo, dòng lỗi trả kèm lý do. */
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

    /** Lỗi kiểm tra dữ liệu đầu tiên của dòng; hợp lệ thì null. */
    private String firstViolation(StudentCreateRequest student) {
        return validator.validate(student).stream()
                .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .orElse(null);
    }

    /** Mã sinh viên, tên đăng nhập và CCCD đã có trong DB, nạp một lần cho cả lô. */
    private record DuplicateIndex(Set<String> codes, Set<String> usernames, Set<String> cccds) {

        /** Nạp các mã, tên đăng nhập, CCCD đã tồn tại cho cả lô. */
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

        /** Lý do trùng của dòng; không trùng thì null. */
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
