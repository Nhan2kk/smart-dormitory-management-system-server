package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageQueryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/room-checkout-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('tra_phong.xem')")
public class StudentRoomCheckoutRequestController {
    private final RoomCheckoutRequestService service;

    public StudentRoomCheckoutRequestController(RoomCheckoutRequestService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "studentRoomCheckoutRequest.getRequests")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> getRequests(@RequestBody(required = false) PageQueryRequest request) {
        PageQueryRequest paging = request == null ? PageQueryRequest.defaults() : request;
        return ResponseEntity.ok(service.getMine(paging.page(), paging.size()));
    }

    @PostMapping("/detail")
    public ResponseEntity<RoomCheckoutRequestResponse> getRequest(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    @PostMapping
    public ResponseEntity<RoomCheckoutRequestResponse> create(
            @Valid @RequestBody RoomCheckoutRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }
}
