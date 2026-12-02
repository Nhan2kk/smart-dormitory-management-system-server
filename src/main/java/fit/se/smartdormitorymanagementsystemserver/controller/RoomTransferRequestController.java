package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferMarkRefundedRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API xử lý yêu cầu chuyển phòng của sinh viên. */
@RestController
@RequestMapping("/management/room-transfer-requests")
public class RoomTransferRequestController {
    private final RoomTransferRequestService service;

    /** Tạo controller dùng service chuyển phòng. */
    public RoomTransferRequestController(RoomTransferRequestService service) {
        this.service = service;
    }

    /** Chi tiết một yêu cầu chuyển phòng. */
    @PostMapping("/detail")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<RoomTransferRequestResponse> getById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Tìm yêu cầu chuyển phòng theo từ khóa, trạng thái; phân trang. */
    @ReadRateLimit(key = "roomTransferRequest.search")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<PageResponse<RoomTransferRequestResponse>> search(
            @RequestBody(required = false) RoomTransferRequestSearchRequest request) {
        RoomTransferRequestSearchRequest filter = request == null ? RoomTransferRequestSearchRequest.defaults() : request;
        return ResponseEntity.ok(service.search(filter.page(), filter.size(), filter.keyword(), filter.status(),
                filter.currentBuilding(), filter.desiredBuilding(), filter.fromDate(), filter.toDate(),
                filter.sortBy(), filter.sortDirection()));
    }

    /** Xem trước chênh lệch tiền phòng giữa phòng cũ và phòng mới. */
    @PostMapping("/price-preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPrice(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.previewPriceDifference(request.id()));
    }

    /** Danh sách tài sản phòng cũ cần kiểm tra khi chuyển đi. */
    @ReadRateLimit(key = "roomTransferRequest.getAssetChecklist")
    @PostMapping("/asset-checklist")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xem')")
    public ResponseEntity<List<AssetChecklistItemResponse>> getAssetChecklist(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getAssetChecklist(request.id()));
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

    /** Duyệt chuyển phòng: chọn giường mới, tính chênh lệch tiền. */
    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomTransferApproveRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    /** Từ chối yêu cầu chuyển phòng kèm lý do. */
    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomTransferProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }

    /** Hoàn tất chuyển phòng bắt buộc (kèm lý do). */
    @PutMapping("/{id}/force-complete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> forceComplete(
            @PathVariable String id, @Valid @RequestBody RoomTransferForceCompleteRequest request) {
        return ResponseEntity.ok(service.forceComplete(id, request));
    }

    /** Ghi nhận đã hoàn phần tiền chênh lệch cho sinh viên. */
    @PutMapping("/{id}/mark-refunded")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('chuyen_phong.xu_ly')")
    public ResponseEntity<RoomTransferRequestResponse> markRefunded(
            @PathVariable String id, @RequestBody(required = false) RoomTransferMarkRefundedRequest request) {
        return ResponseEntity.ok(service.markRefunded(id, request));
    }
}
