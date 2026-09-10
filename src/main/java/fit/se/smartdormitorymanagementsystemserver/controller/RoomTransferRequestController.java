package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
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
@RequestMapping("/room-transfer-requests")
public class RoomTransferRequestController {
    private final RoomTransferRequestService service;

    public RoomTransferRequestController(RoomTransferRequestService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<RoomTransferRequestResponse> create(
            @Valid @RequestBody RoomTransferRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @GetMapping("/me")
    public ResponseEntity<PageResponse<RoomTransferRequestResponse>> getMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomTransferRequestResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping
    public ResponseEntity<PageResponse<RoomTransferRequestResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String currentBuilding,
            @RequestParam(required = false) String desiredBuilding,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate) {
        return ResponseEntity.ok(
                service.search(page, size, keyword, status, currentBuilding, desiredBuilding, fromDate, toDate));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<RoomTransferRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<RoomTransferRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }
}
