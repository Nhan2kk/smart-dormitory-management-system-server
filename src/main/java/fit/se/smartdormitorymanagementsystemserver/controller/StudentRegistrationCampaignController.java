package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.service.StudentRegistrationCampaignService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/registration-campaigns")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('dang_ky.xem')")
public class StudentRegistrationCampaignController {
    private final StudentRegistrationCampaignService service;

    public StudentRegistrationCampaignController(StudentRegistrationCampaignService service) {
        this.service = service;
    }

    @PostMapping("/current")
    public ResponseEntity<StudentRegistrationCampaignStateResponse> current() {
        return ResponseEntity.ok(service.current());
    }
}
