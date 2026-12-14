package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRefundPreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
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

/** API xử lý yêu cầu trả phòng của sinh viên. */
@RestController
@RequestMapping("/management/room-checkout-requests")
public class RoomCheckoutRequestController {
    private final RoomCheckoutRequestService service;

    /** Tạo controller dùng service trả phòng. */
    public RoomCheckoutRequestController(RoomCheckoutRequestService service) {
        this.service = service;
    }

    /** Chi tiết một yêu cầu trả phòng. */
    @PostMapping("/detail")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<RoomCheckoutRequestResponse> getById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Tìm yêu cầu trả phòng theo từ khóa, trạng thái, loại; phân trang. */
    @ReadRateLimit(key = "roomCheckoutRequest.search")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<PageResponse<RoomCheckoutRequestResponse>> search(
            @RequestBody(required = false) RoomCheckoutRequestSearchRequest request) {
        RoomCheckoutRequestSearchRequest filter = request == null ? RoomCheckoutRequestSearchRequest.defaults() : request;
        return ResponseEntity.ok(service.search(filter.page(), filter.size(), filter.keyword(), filter.status(),
                filter.building(), filter.room(), filter.requestType(), filter.stayTermId(), filter.sortBy(), filter.sortDirection()));
    }

    /** Danh sách tài sản trong phòng cần kiểm tra khi trả phòng. */
    @ReadRateLimit(key = "roomCheckoutRequest.getAssetChecklist")
    @PostMapping("/asset-checklist")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<List<AssetChecklistItemResponse>> getAssetChecklist(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getAssetChecklist(request.id()));
    }

    /** Xem trước số tiền hoàn lại (lệ phí còn lại trừ bồi thường, công nợ). */
    @PostMapping("/refund-preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xem')")
    public ResponseEntity<RoomCheckoutRefundPreviewResponse> previewRefund(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.previewRefund(request.id()));
    }

    /** Tiếp nhận yêu cầu và hẹn lịch kiểm tra phòng. */
    @PutMapping("/{id}/accept")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> accept(
            @PathVariable String id, @Valid @RequestBody RoomCheckoutAcceptRequest request) {
        return ResponseEntity.ok(service.accept(id, request));
    }

    /** Ghi kết quả kiểm tra tài sản và khoản bồi thường. */
    @PutMapping("/{id}/inspection")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> inspect(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutInspectionRequest request) {
        return ResponseEntity.ok(service.inspect(id, request));
    }

    /** Duyệt trả phòng: giải phóng giường, chốt hoàn tiền. */
    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutApproveRequest request) {
        return ResponseEntity.ok(service.approve(id, request));
    }

    /** Hoàn tất trả phòng bắt buộc khi sinh viên không đến (kèm lý do). */
    @PutMapping("/{id}/force-complete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> forceComplete(
            @PathVariable String id, @Valid @RequestBody RoomCheckoutForceCompleteRequest request) {
        return ResponseEntity.ok(service.forceComplete(id, request));
    }

    /** Từ chối yêu cầu trả phòng kèm lý do. */
    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tra_phong.xu_ly')")
    public ResponseEntity<RoomCheckoutRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RoomCheckoutProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }
}
