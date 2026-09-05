package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentStatisticsResponse;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/students")
public class StudentController {
    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<StudentResponse>> getStudents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) String course,
            @RequestParam(required = false) String roomNumber,
            @RequestParam(required = false) String residencyStatus) {
        return ResponseEntity.ok(studentService.getStudents(
                page, size, keyword, status, faculty, course, roomNumber, residencyStatus));
    }

    @GetMapping("/statistics")
    public ResponseEntity<StudentStatisticsResponse> getStatistics() {
        return ResponseEntity.ok(studentService.getStudentStatistics());
    }

    @PostMapping("/me")
    public ResponseEntity<StudentResponse> getCurrentStudent(Principal principal) {
        return ResponseEntity.ok(studentService.getCurrentStudent(principal.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudentResponse> getStudentById(@PathVariable String id) {
        return ResponseEntity.ok(studentService.getStudentById(id));
    }

    @PostMapping({"/searchRequest", "/search"})
    public ResponseEntity<PageResponse<StudentResponse>> searchStudents(
            @Valid @RequestBody StudentSearchRequest request) {
        return ResponseEntity.ok(studentService.getStudents(
                request.page(),
                request.size(),
                request.keyword(),
                request.status(),
                request.faculty(),
                request.course(),
                request.roomNumber(),
                request.residencyStatus()));
    }
}
