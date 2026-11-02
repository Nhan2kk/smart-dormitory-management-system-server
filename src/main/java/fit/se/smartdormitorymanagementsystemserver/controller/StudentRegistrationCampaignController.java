package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API sinh viên xem đợt đăng ký KTX đang mở. */
@RestController
@RequestMapping("/student/registration-campaigns")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('dang_ky.xem')")
public class StudentRegistrationCampaignController {
    private final RegistrationCampaignService service;

    /** Tạo controller dùng service đợt đăng ký. */
    public StudentRegistrationCampaignController(RegistrationCampaignService service) {
        this.service = service;
    }

    /** Đợt đăng ký đang mở và sinh viên có thuộc đối tượng được đăng ký không. */
    @ReadRateLimit(key = "studentRegistrationCampaign.current")
    @PostMapping("/current")
    public ResponseEntity<StudentRegistrationCampaignStateResponse> current() {
        return ResponseEntity.ok(service.current());
    }
}
