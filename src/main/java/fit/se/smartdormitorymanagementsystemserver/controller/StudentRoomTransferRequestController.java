package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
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
@RequestMapping("/student/room-transfer-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('chuyen_phong.xem')")
public class StudentRoomTransferRequestController {
    private final RoomTransferRequestService service;

    public StudentRoomTransferRequestController(RoomTransferRequestService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PageResponse<RoomTransferRequestResponse>> getRequests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomTransferRequestResponse> getRequest(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping("/{id}/price-preview")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPrice(@PathVariable String id) {
        return ResponseEntity.ok(service.previewPriceDifference(id));
    }

    @GetMapping("/price-preview")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPriceByRoom(
            @RequestParam String desiredRoomId) {
        return ResponseEntity.ok(service.previewPriceDifferenceByRoom(desiredRoomId));
    }

    @PostMapping
    public ResponseEntity<RoomTransferRequestResponse> create(
            @Valid @RequestBody RoomTransferRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }
}
