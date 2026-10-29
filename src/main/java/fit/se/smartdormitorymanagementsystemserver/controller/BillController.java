package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.service.BillService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/bills")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('hoa_don.xem')")
public class BillController {
    private final BillService service;

    public BillController(BillService service) {
        this.service = service;
    }

    @PostMapping("/detail")
    public ResponseEntity<BillResponse> getById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    @ReadRateLimit(key = "bill.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<BillResponse>> search(@RequestBody(required = false) BillSearchRequest request) {
        BillSearchRequest filter = request == null ? BillSearchRequest.defaults() : request;
        return ResponseEntity.ok(service.search(
                filter.page(), filter.size(), filter.studentId(), filter.status(), filter.billType(), filter.keyword()));
    }
}
