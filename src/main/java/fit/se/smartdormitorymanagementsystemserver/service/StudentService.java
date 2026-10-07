package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentExportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentStatisticsResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentEmergencyContactRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {
    /** Giới hạn số dòng một file xuất để tránh dựng workbook quá lớn trong bộ nhớ. */
    private static final int MAX_EXPORT_ROWS = 20_000;

    private final StudentRepository studentRepository;
    private final StudentEmergencyContactRepository emergencyContactRepository;

    public StudentService(
            StudentRepository studentRepository,
            StudentEmergencyContactRepository emergencyContactRepository) {
        this.studentRepository = studentRepository;
        this.emergencyContactRepository = emergencyContactRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentResponse> getStudents(
            int page, int size, String keyword, String statusValue, String roomNumber) {
        return getStudents(page, size, keyword, statusValue, null, null, roomNumber, null);
    }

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
        StudentStatus status = resolveStatusFilter(statusValue, residencyStatus);
        var pageable = PageRequest.of(page, size, resolveSort(sortBy, sortDirection));
        Page<Student> students = studentRepository.findAll(
                buildSpecification(
                        normalizedKeyword, normalizedFaculty, normalizedCourse, status, normalizedRoomNumber),
                pageable);
        // Danh sách trả đủ thông tin (kể cả người liên hệ khẩn cấp) — nạp 1 lần cho cả trang để tránh N+1.
        Map<String, List<StudentEmergencyContact>> contactsByStudent = emergencyContactRepository
                .findAllByStudentIdInOrderByCreatedAtAsc(
                        students.getContent().stream().map(Student::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(contact -> contact.getStudent().getId()));
        return PageResponse.from(students.map(
                student -> StudentResponse.from(student, contactsByStudent.getOrDefault(student.getId(), List.of()))));
    }

    /** Toàn bộ sinh viên khớp bộ lọc của màn danh sách, dùng để xuất Excel (không phân trang). */
    @Transactional(readOnly = true)
    public List<StudentResponse> findAllForExport(StudentExportRequest request) {
        StudentStatus status = resolveStatusFilter(null, request.residencyStatus());
        var pageable = PageRequest.of(
                0, MAX_EXPORT_ROWS, resolveSort(request.sortBy(), request.sortDirection()));
        return studentRepository.findAll(
                        buildSpecification(
                                normalizeKeyword(request.keyword()),
                                normalizeKeyword(request.faculty()),
                                normalizeKeyword(request.course()),
                                status,
                                normalizeKeyword(request.roomNumber())),
                        pageable)
                .map(StudentResponse::from)
                .getContent();
    }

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
        return new StudentStatisticsResponse(totalStudents, maleCount, femaleCount);
    }

    @Transactional(readOnly = true)
    public StudentResponse getStudentById(String id) {
        Student student = studentRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sinh viên"));
        return toDetailResponse(student);
    }

    @Transactional(readOnly = true)
    public StudentResponse getCurrentStudent(String username) {
        Student student = studentRepository
                .findByUsername(username)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Tài khoản hiện tại không có hồ sơ sinh viên"));
        return toDetailResponse(student);
    }

    private StudentResponse toDetailResponse(Student student) {
        return StudentResponse.from(
                student,
                emergencyContactRepository.findAllByStudentIdOrderByCreatedAtAsc(student.getId()));
    }

    private Specification<Student> buildSpecification(
            String keyword,
            String faculty,
            String course,
            StudentStatus status,
            String roomNumber) {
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
        return specification;
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim();
    }

    private StudentStatus resolveStatusFilter(String statusValue, String residencyStatus) {
        StudentStatus status = parseStatus(statusValue);
        if (status != null) {
            return status;
        }
        if (residencyStatus == null || residencyStatus.isBlank() || residencyStatus.equalsIgnoreCase("all")) {
            return null;
        }
        return switch (residencyStatus.trim().toLowerCase(Locale.ROOT)) {
            case "resident" -> StudentStatus.ACTIVE;
            case "pending" -> StudentStatus.RESERVED;
            case "checked_out" -> StudentStatus.INACTIVE;
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái lưu trú không hợp lệ");
        };
    }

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

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 500) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 500");
        }
    }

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
}
