package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/residency-records")
public class ResidencyRecordController {
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;

    public ResidencyRecordController(
            CurrentUserService currentUserService, ResidencyRecordService residencyRecordService) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
    }

    @GetMapping("/me")
    public ResponseEntity<ResidencyRecordResponse> getMyCurrentResidency() {
        String studentId = currentUserService.getCurrentStudent().getId();
        return ResponseEntity.ok(residencyRecordService.getCurrentOrThrow(studentId));
    }

    @GetMapping
    public ResponseEntity<PageResponse<ResidencyRecordResponse>> getResidencyRecords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String recordType) {
        currentUserService.requireStaff();
        return ResponseEntity.ok(residencyRecordService.getRecords(page, size, studentId, recordType));
    }
}
