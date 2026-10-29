package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/residency-records")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('ho_so_cu_tru.xem')")
public class ResidencyRecordController {
    private final ResidencyRecordService residencyRecordService;

    public ResidencyRecordController(ResidencyRecordService residencyRecordService) {
        this.residencyRecordService = residencyRecordService;
    }

    @ReadRateLimit(key = "residencyRecord.getResidencyRecords")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<ResidencyRecordResponse>> getResidencyRecords(
            @RequestBody(required = false) ResidencyRecordSearchRequest request) {
        ResidencyRecordSearchRequest filter = request == null ? ResidencyRecordSearchRequest.defaults() : request;
        return ResponseEntity.ok(residencyRecordService.getRecords(
                filter.page(), filter.size(), filter.studentId(), filter.keyword(), filter.recordType(), filter.schoolYear()));
    }
}
