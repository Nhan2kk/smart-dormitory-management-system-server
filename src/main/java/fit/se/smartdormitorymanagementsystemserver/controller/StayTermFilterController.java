package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermFilterOptionsResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ô lọc kỳ lưu trú dùng chung cho các màn quản lý (mọi nhân viên đều đọc được). */
@RestController
@RequestMapping("/management/stay-term-filter")
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE')")
public class StayTermFilterController {
    private final StayTermFilterService service;

    /** Tạo controller dùng service lọc theo kỳ. */
    public StayTermFilterController(StayTermFilterService service) {
        this.service = service;
    }

    /** Các kỳ lưu trú và kỳ chọn sẵn khi mở màn. */
    @ReadRateLimit(key = "stayTermFilter.options")
    @PostMapping("/options")
    public ResponseEntity<StayTermFilterOptionsResponse> options() {
        return ResponseEntity.ok(service.options());
    }
}
