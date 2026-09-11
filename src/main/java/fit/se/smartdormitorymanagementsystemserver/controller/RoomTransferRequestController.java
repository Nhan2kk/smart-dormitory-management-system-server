package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/room-transfer-requests")
public class RoomTransferRequestController {
    private final RoomTransferRequestService service;

    public RoomTransferRequestController(RoomTransferRequestService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<RoomTransferRequestResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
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
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }
}
