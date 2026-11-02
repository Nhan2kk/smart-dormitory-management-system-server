package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageQueryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRoomPricePreviewRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API yêu cầu chuyển phòng của sinh viên. */
@RestController
@RequestMapping("/student/room-transfer-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('chuyen_phong.xem')")
public class StudentRoomTransferRequestController {
    private final RoomTransferRequestService service;

    /** Tạo controller dùng service chuyển phòng. */
    public StudentRoomTransferRequestController(RoomTransferRequestService service) {
        this.service = service;
    }

    /** Yêu cầu chuyển phòng của sinh viên, phân trang. */
    @ReadRateLimit(key = "studentRoomTransferRequest.getRequests")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<RoomTransferRequestResponse>> getRequests(@RequestBody(required = false) PageQueryRequest request) {
        PageQueryRequest paging = request == null ? PageQueryRequest.defaults() : request;
        return ResponseEntity.ok(service.getMine(paging.page(), paging.size()));
    }

    /** Chi tiết một yêu cầu chuyển phòng của sinh viên. */
    @PostMapping("/detail")
    public ResponseEntity<RoomTransferRequestResponse> getRequest(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Chênh lệch giá của một yêu cầu chuyển phòng đã tạo. */
    @PostMapping("/request-price-preview")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPrice(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.previewPriceDifference(request.id()));
    }

    /** Chênh lệch giá khi chọn phòng muốn chuyển tới, trước khi tạo yêu cầu. */
    @PostMapping("/price-preview")
    public ResponseEntity<RoomTransferPricePreviewResponse> previewPriceByRoom(
            @Valid @RequestBody RoomTransferRoomPricePreviewRequest request) {
        return ResponseEntity.ok(service.previewPriceDifferenceByRoom(request.desiredRoomId()));
    }

    /** Gửi yêu cầu chuyển phòng (phòng mong muốn, lý do). */
    @PostMapping
    public ResponseEntity<RoomTransferRequestResponse> create(
            @Valid @RequestBody RoomTransferRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }
}
