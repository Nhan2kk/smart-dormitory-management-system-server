package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferMarkRefundedRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import java.util.List;
import jakarta.validation.Valid;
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

    @GetMapping("/{id}/price-preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPrice(@PathVariable String id) {
        return ResponseEntity.ok(service.previewPriceDifference(id));
    }

    @GetMapping("/{id}/asset-checklist")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<List<AssetChecklistItemResponse>> getAssetChecklist(@PathVariable String id) {
        return ResponseEntity.ok(service.getAssetChecklist(id));
    }

    /** Tiếp nhận yêu cầu + chốt ngày kiểm tra tài sản phòng cũ (pending → inspection_scheduled). */
    @PutMapping("/{id}/accept")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> accept(
            @PathVariable String id, @Valid @RequestBody RoomTransferAcceptRequest request) {
        return ResponseEntity.ok(service.accept(id, request));
    }

    /** Lưu kết quả kiểm tra tài sản phòng cũ (inspection_scheduled → inspected). */
    @PutMapping("/{id}/inspection")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> inspect(
            @PathVariable String id, @RequestBody(required = false) RoomTransferInspectionRequest request) {
        return ResponseEntity.ok(service.inspect(id, request));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomTransferApproveRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }

    @PutMapping("/{id}/force-complete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> forceComplete(
            @PathVariable String id, @Valid @RequestBody RoomTransferForceCompleteRequest request) {
        return ResponseEntity.ok(service.forceComplete(id, request));
    }

    @PutMapping("/{id}/mark-refunded")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> markRefunded(
            @PathVariable String id, @RequestBody(required = false) RoomTransferMarkRefundedRequest request) {
        return ResponseEntity.ok(service.markRefunded(id, request));
    }
}
