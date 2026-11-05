package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.RoommateResponse;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.service.RoommateService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API sinh viên xem hồ sơ cư trú của mình. */
@RestController
@RequestMapping("/student/residency-records")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('ho_so_cu_tru.xem')")
public class StudentResidencyRecordController {
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final RoommateService roommateService;

    /** Tạo controller dùng service người dùng hiện tại, hồ sơ cư trú và bạn cùng phòng. */
    public StudentResidencyRecordController(
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            RoommateService roommateService) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.roommateService = roommateService;
    }

    /** POST cho web mới; không nhận studentId từ client. GET cũ còn giữ để tương thích mobile. */
    @PostMapping
    public ResponseEntity<ResidencyRecordResponse> getCurrentResidency() {
        String studentId = currentUserService.getCurrentStudent().getId();
        return ResponseEntity.ok(residencyRecordService.getCurrentOrThrow(studentId));
    }

    /** Sinh viên đang ở cùng phòng với sinh viên hiện tại (gồm cả chính mình). */
    @PostMapping("/roommates")
    public ResponseEntity<List<RoommateResponse>> getRoommates() {
        String studentId = currentUserService.getCurrentStudent().getId();
        return ResponseEntity.ok(roommateService.roommates(studentId));
    }
}
