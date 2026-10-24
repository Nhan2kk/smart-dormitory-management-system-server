package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRefundPreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/management/room-checkout-requests")
public class RoomCheckoutRequestController {
    private final RoomCheckoutRequestService service;

    public RoomCheckoutRequestController(RoomCheckoutRequestService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<RoomCheckoutRequestResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String building,
            @RequestParam(required = false) String room,
            @RequestParam(required = false) String requestType) {
        return ResponseEntity.ok(service.search(page, size, keyword, status, building, room, requestType));
    }

    @GetMapping("/{id}/asset-checklist")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<List<AssetChecklistItemResponse>> getAssetChecklist(@PathVariable String id) {
        return ResponseEntity.ok(service.getAssetChecklist(id));
    }

    @GetMapping("/{id}/refund-preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<RoomCheckoutRefundPreviewResponse> previewRefund(@PathVariable String id) {
        return ResponseEntity.ok(service.previewRefund(id));
    }

    @PutMapping("/{id}/accept")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> accept(
            @PathVariable String id, @Valid @RequestBody RoomCheckoutAcceptRequest request) {
        return ResponseEntity.ok(service.accept(id, request));
    }

    @PutMapping("/{id}/inspection")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> inspect(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutInspectionRequest request) {
        return ResponseEntity.ok(service.inspect(id, request));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutApproveRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PutMapping("/{id}/force-complete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> forceComplete(
            @PathVariable String id, @Valid @RequestBody RoomCheckoutForceCompleteRequest request) {
        return ResponseEntity.ok(service.forceComplete(id, request));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }
}
