package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentFilterOptionsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentTransactionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Màn quản lý thanh toán: khoản phải thu và giao dịch đã thanh toán của toàn hệ thống. */
@RestController
@RequestMapping("/management/payments")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don.xem')")
public class PaymentLedgerController {
    private final PaymentLedgerService service;

    /** Tạo controller dùng service sổ thu tiền. */
    public PaymentLedgerController(PaymentLedgerService service) {
        this.service = service;
    }

    /** Các khoản phải thu (lệ phí, điện nước...) theo bộ lọc, phân trang. */
    @ReadRateLimit(key = "paymentLedger.searchReceivables")
    @PostMapping("/receivables/search")
    public ResponseEntity<PageResponse<ReceivableResponse>> searchReceivables(
            @RequestBody(required = false) PaymentLedgerSearchRequest request) {
        return ResponseEntity.ok(service.searchReceivables(request));
    }

    /** Tổng phải thu, đã thu, còn nợ theo cùng bộ lọc. */
    @PostMapping("/receivables/summary")
    public ResponseEntity<ReceivableSummaryResponse> summarizeReceivables(
            @RequestBody(required = false) PaymentLedgerSearchRequest request) {
        return ResponseEntity.ok(service.summarizeReceivables(request));
    }

    /** Các giao dịch thanh toán đã ghi nhận, phân trang. */
    @ReadRateLimit(key = "paymentLedger.searchTransactions")
    @PostMapping("/transactions/search")
    public ResponseEntity<PageResponse<PaymentTransactionResponse>> searchTransactions(
            @RequestBody(required = false) PaymentLedgerSearchRequest request) {
        return ResponseEntity.ok(service.searchTransactions(request));
    }

    /** Giá trị cho các ô lọc (loại khoản thu, trạng thái, kênh thanh toán). */
    @ReadRateLimit(key = "paymentLedger.filterOptions")
    @PostMapping("/filter-options")
    public ResponseEntity<PaymentFilterOptionsResponse> filterOptions() {
        return ResponseEntity.ok(service.filterOptions());
    }
}
