package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {
    private final StudentRepository studentRepository;

    public StudentService(StudentRepository studentRepository) {
        this.studentRepository = studentRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentResponse> getStudents(
            int page, int size, String keyword, String statusValue, String roomNumber) {
        validatePage(page, size);
        String normalizedKeyword = normalizeKeyword(keyword);
        String normalizedRoomNumber = normalizeKeyword(roomNumber);
        StudentStatus status = parseStatus(statusValue);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(
                studentRepository
                        .findAll(buildSpecification(normalizedKeyword, status, normalizedRoomNumber), pageable)
                        .map(StudentResponse::from));
    }

    private Specification<Student> buildSpecification(
            String keyword, StudentStatus status, String roomNumber) {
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
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
