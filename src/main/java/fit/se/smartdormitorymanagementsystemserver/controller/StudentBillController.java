package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillPayRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.service.BillService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/bills")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('hoa_don.xem')")
public class StudentBillController {
    private final BillService service;
    private final RoomTransferRequestService roomTransferRequestService;
    private final RoomCheckoutRequestService roomCheckoutRequestService;

    public StudentBillController(
            BillService service,
            RoomTransferRequestService roomTransferRequestService,
            RoomCheckoutRequestService roomCheckoutRequestService) {
        this.service = service;
        this.roomTransferRequestService = roomTransferRequestService;
        this.roomCheckoutRequestService = roomCheckoutRequestService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<BillResponse>> getBills(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.getMine(page, size, status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BillResponse> getBill(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping("/{id}/payment")
    public ResponseEntity<BillResponse> pay(
            @PathVariable String id,
            @RequestBody(required = false) BillPayRequest request) {
        BillResponse response = service.pay(id, request);
        if ("roomTransferRequest".equals(response.sourceType())) {
            roomTransferRequestService.syncSettlementAfterPayment(response.sourceId());
        }
        // Mọi loại hoá đơn đều có thể là điều kiện cuối cùng để hoàn tất yêu cầu trả phòng đang chờ tất toán.
        roomCheckoutRequestService.syncSettlementAfterPayment(response);
        return ResponseEntity.ok(response);
    }
}
