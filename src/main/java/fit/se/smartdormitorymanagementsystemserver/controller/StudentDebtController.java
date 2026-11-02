package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.StudentDebtService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Màn công nợ của sinh viên: tổng hợp và danh sách khoản phải trả / đã trả của chính sinh viên. */
@RestController
@RequestMapping("/student/debts")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('hoa_don.xem')")
public class StudentDebtController {
    private final StudentDebtService service;

    /** Tạo controller dùng service công nợ sinh viên. */
    public StudentDebtController(StudentDebtService service) {
        this.service = service;
    }

    /** Tổng công nợ và số sinh viên đang nợ. */
    @PostMapping("/summary")
    public ResponseEntity<StudentDebtSummaryResponse> summary() {
        return ResponseEntity.ok(service.summary());
    }

    /** Sinh viên còn nợ kèm số tiền và khoản nợ, phân trang. */
    @ReadRateLimit(key = "studentDebt.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<StudentDebtResponse>> search(
            @RequestBody(required = false) StudentDebtSearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }
}
