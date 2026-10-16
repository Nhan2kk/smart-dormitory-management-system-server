package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/residency-records")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('ho_so_cu_tru.xem')")
public class ResidencyRecordController {
    private final ResidencyRecordService residencyRecordService;

    public ResidencyRecordController(ResidencyRecordService residencyRecordService) {
        this.residencyRecordService = residencyRecordService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<ResidencyRecordResponse>> getResidencyRecords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String recordType,
            // Niên khóa (khóa nhập học của sinh viên) dạng "2023-2024"; bỏ trống hoặc "all" = mọi niên khóa.
            @RequestParam(required = false) String schoolYear) {
        return ResponseEntity.ok(
                residencyRecordService.getRecords(page, size, studentId, keyword, recordType, schoolYear));
    }
}
