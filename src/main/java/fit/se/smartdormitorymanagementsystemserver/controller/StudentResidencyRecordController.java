package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/residency-records")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('ho_so_cu_tru.xem')")
public class StudentResidencyRecordController {
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;

    public StudentResidencyRecordController(
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
    }

    /** POST cho web mới; không nhận studentId từ client. GET cũ còn giữ để tương thích mobile. */
    @PostMapping
    public ResponseEntity<ResidencyRecordResponse> readCurrentResidence() {
        return getCurrentResidency();
    }

    @GetMapping
    public ResponseEntity<ResidencyRecordResponse> getCurrentResidency() {
        String studentId = currentUserService.getCurrentStudent().getId();
        return ResponseEntity.ok(residencyRecordService.getCurrentOrThrow(studentId));
    }
}
