package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordSummary;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordSummaryRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API tra cứu hồ sơ cư trú (lịch sử vào/ra, chuyển phòng) của sinh viên. */
@RestController
@RequestMapping("/management/residency-records")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('ho_so_cu_tru.xem')")
public class ResidencyRecordController {
    private final ResidencyRecordService residencyRecordService;

    /** Tạo controller dùng service hồ sơ cư trú. */
    public ResidencyRecordController(ResidencyRecordService residencyRecordService) {
        this.residencyRecordService = residencyRecordService;
    }

    /** Tìm hồ sơ cư trú theo sinh viên, loại, năm học, từ khóa; phân trang. */
    @ReadRateLimit(key = "residencyRecord.getResidencyRecords")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<ResidencyRecordResponse>> getResidencyRecords(
            @RequestBody(required = false) ResidencyRecordSearchRequest request) {
        ResidencyRecordSearchRequest filter = request == null ? ResidencyRecordSearchRequest.defaults() : request;
        return ResponseEntity.ok(residencyRecordService.getRecords(
                filter.page(), filter.size(), filter.studentId(), filter.keyword(), filter.recordType(), filter.schoolYear(), filter.stayTermId(),
                filter.sortBy(), filter.sortDirection()));
    }

    /** Số hồ sơ theo từng loại (tất cả, vào ở mới, chuyển phòng, trả phòng) với cùng bộ lọc. */
    @ReadRateLimit(key = "residencyRecord.summary")
    @PostMapping("/summary")
    public ResponseEntity<ResidencyRecordSummary> summary(
            @RequestBody(required = false) ResidencyRecordSummaryRequest request) {
        ResidencyRecordSummaryRequest filter = request == null ? ResidencyRecordSummaryRequest.defaults() : request;
        return ResponseEntity.ok(
                residencyRecordService.summarize(filter.studentId(), filter.keyword(), filter.schoolYear(), filter.stayTermId()));
    }
}
