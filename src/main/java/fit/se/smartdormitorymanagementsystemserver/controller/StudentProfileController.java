package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/profile")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('sinh_vien.xem')")
public class StudentProfileController {
    private final CurrentUserService currentUserService;
    private final StudentService studentService;

    public StudentProfileController(CurrentUserService currentUserService, StudentService studentService) {
        this.currentUserService = currentUserService;
        this.studentService = studentService;
    }

    /** POST cho web mới; giữ GET cũ trong giai đoạn các client đang deploy chuyển đổi. */
    @PostMapping
    public ResponseEntity<StudentResponse> readProfile() {
        return getProfile();
    }

    @GetMapping
    public ResponseEntity<StudentResponse> getProfile() {
        return ResponseEntity.ok(studentService.getCurrentStudent(
                currentUserService.requireCurrentUser().getUsername()));
    }
}
