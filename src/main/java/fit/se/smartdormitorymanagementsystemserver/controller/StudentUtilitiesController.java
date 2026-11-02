package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.StudentUtilitiesService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API sinh viên xem điện nước tiêu thụ của phòng. */
@RestController
@RequestMapping("/student/utilities")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('hoa_don.xem')")
public class StudentUtilitiesController {
    private final StudentUtilitiesService studentUtilitiesService;

    /** Tạo controller dùng service điện nước của sinh viên. */
    public StudentUtilitiesController(StudentUtilitiesService studentUtilitiesService) {
        this.studentUtilitiesService = studentUtilitiesService;
    }

    /** Tháng cần xem, dạng {@code yyyy-MM}; bỏ trống là tháng hiện tại. */
    public record MonthRequest(String month) {}

    /** Điện nước theo giờ/ngày của phòng sinh viên trong tháng (chỉ từ lúc sinh viên nhận phòng). */
    @ReadRateLimit(key = "studentUtilities.getMyUtilities")
    @PostMapping
    public ResponseEntity<String> getMyUtilities(@RequestBody(required = false) MonthRequest body) {
        String result = studentUtilitiesService.getMyUtilities(body != null ? body.month() : null);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(result);
    }
}
