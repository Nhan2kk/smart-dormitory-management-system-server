package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.payment.SepayReconciliationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tab Đối soát: giao dịch SePay thuộc hệ thống và thao tác đánh dấu đã xử lý. */
@RestController
@RequestMapping("/management/payments/sepay-transactions")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don.xem')")
public class SepayReconciliationController {
    private final SepayReconciliationService service;

    /** Tạo controller dùng service đối soát giao dịch SePay. */
    public SepayReconciliationController(SepayReconciliationService service) {
        this.service = service;
    }

    /** @param processingStatus MATCHED | REVIEW_REQUIRED | RESOLVED | all */
    public record SearchRequest(
            Integer page,
            Integer size,
            String processingStatus,
            String keyword,
            String sortBy,
            String sortDirection) {}

    /** Ghi chú khi xử lý xong một giao dịch. */
    public record ResolutionRequest(String note) {}

    /** Giao dịch ngân hàng từ SePay theo trạng thái xử lý, từ khóa; phân trang. */
    @ReadRateLimit(key = "sepayReconciliation.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<SepayReconciliationResponse>> search(
            @RequestBody(required = false) SearchRequest request) {
        SearchRequest value = request == null ? new SearchRequest(null, null, null, null, null, null) : request;
        return ResponseEntity.ok(service.search(
                value.page(), value.size(), value.processingStatus(), value.keyword(), value.sortBy(),
                value.sortDirection()));
    }

    /** Số giao dịch theo trạng thái đối soát. */
    @PostMapping("/summary")
    public ResponseEntity<SepayReconciliationSummaryResponse> summary() {
        return ResponseEntity.ok(service.summary());
    }

    /** Đánh dấu đã xử lý tay một giao dịch không khớp (kèm ghi chú). */
    @PostMapping("/{id}/resolution")
    public ResponseEntity<SepayReconciliationResponse> resolve(
            @PathVariable long id, @RequestBody ResolutionRequest request) {
        return ResponseEntity.ok(service.resolve(id, request == null ? null : request.note()));
    }
}
