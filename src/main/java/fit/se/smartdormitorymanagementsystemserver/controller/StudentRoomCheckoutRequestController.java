package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import jakarta.validation.Valid;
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
@RequestMapping("/student/room-checkout-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('tra_phong.xem')")
public class StudentRoomCheckoutRequestController {
    private final RoomCheckoutRequestService service;

    public StudentRoomCheckoutRequestController(RoomCheckoutRequestService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> getRequests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomCheckoutRequestResponse> getRequest(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    public ResponseEntity<RoomCheckoutRequestResponse> create(
            @Valid @RequestBody RoomCheckoutRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }
}
