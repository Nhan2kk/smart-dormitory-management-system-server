package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.StudentBillSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentStatusResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.BillService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.BillPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Hoá đơn của sinh viên. Thanh toán bằng QR SePay: {@code payment-init} lấy mã, chỉ webhook SePay
 * đã xác thực mới chuyển hoá đơn sang đã thanh toán (sinh viên không tự xác nhận).
 */
@RestController
@RequestMapping("/student/bills")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('hoa_don.xem')")
public class StudentBillController {
    private final BillService service;
    private final BillPaymentService paymentService;

    /** Tạo controller dùng service hóa đơn và thanh toán. */
    public StudentBillController(BillService service, BillPaymentService paymentService) {
        this.service = service;
        this.paymentService = paymentService;
    }

    /** Hóa đơn của sinh viên theo trạng thái, phân trang. */
    @ReadRateLimit(key = "studentBill.getBills")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<BillResponse>> getBills(
            @RequestBody(required = false) StudentBillSearchRequest request) {
        StudentBillSearchRequest filter = request == null ? StudentBillSearchRequest.defaults() : request;
        return ResponseEntity.ok(service.getMine(filter.page(), filter.size(), filter.status()));
    }

    /** Chi tiết một hóa đơn của sinh viên. */
    @PostMapping("/detail")
    public ResponseEntity<BillResponse> getBill(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Tạo mã QR chuyển khoản để thanh toán hóa đơn. */
    @PostMapping("/{id}/payment-init")
    public ResponseEntity<BillPaymentQrResponse> initPayment(@PathVariable String id) {
        return ResponseEntity.ok(paymentService.initPayment(id));
    }

    /** Trạng thái thanh toán hóa đơn (chờ, đã thanh toán, hết hạn QR). */
    @PostMapping("/{id}/payment-status")
    public ResponseEntity<BillPaymentStatusResponse> paymentStatus(@PathVariable String id) {
        return ResponseEntity.ok(paymentService.getStatus(id));
    }
}
