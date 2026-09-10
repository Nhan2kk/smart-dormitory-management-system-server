package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/room-checkout-requests")
public class RoomCheckoutRequestController {
    private final RoomCheckoutRequestService service;

    public RoomCheckoutRequestController(RoomCheckoutRequestService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<RoomCheckoutRequestResponse> create(
            @Valid @RequestBody RoomCheckoutRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @GetMapping("/me")
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> getMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomCheckoutRequestResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) String room) {
        return ResponseEntity.ok(service.search(page, size, keyword, status, building, room));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<RoomCheckoutRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutProcessRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<RoomCheckoutRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }
}
