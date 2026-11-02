package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.checkin.AssetEvaluationUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInRoomTransferCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInSubmitRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInSubmitResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.CheckInService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API nhận phòng của sinh viên: kiểm tra tài sản và xác nhận nhận phòng. */
@RestController
@RequestMapping("/student/check-in")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('nhan_phong.xem')")
public class CheckInController {
    private final CheckInService checkInService;

    /** Tạo controller dùng service nhận phòng. */
    public CheckInController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    /** Biên bản nhận phòng hiện tại của sinh viên. */
    @PostMapping
    public ResponseEntity<CheckInRecordResponse> getMine() {
        return ResponseEntity.ok(checkInService.getMine());
    }

    /** Ghi tình trạng một tài sản khi nhận phòng. */
    @PutMapping("/{id}/assets/{assetId}")
    public ResponseEntity<CheckInRecordResponse> updateAsset(
            @PathVariable String id,
            @PathVariable String assetId,
            @Valid @RequestBody AssetEvaluationUpdateRequest request) {
        return ResponseEntity.ok(checkInService.updateAssetEvaluation(id, assetId, request));
    }

    /** Xác nhận hoàn tất nhận phòng. */
    @PostMapping("/{id}/submit")
    public ResponseEntity<CheckInSubmitResponse> submit(
            @PathVariable String id, @Valid @RequestBody CheckInSubmitRequest request) {
        return ResponseEntity.ok(checkInService.submit(id, request));
    }

    /** Yêu cầu chuyển phòng ngay khi nhận phòng (phòng không đúng như cam kết). */
    @PostMapping("/{id}/room-transfer-request")
    public ResponseEntity<RoomTransferRequestResponse> createRoomTransferRequest(
            @PathVariable String id, @Valid @RequestBody CheckInRoomTransferCreateRequest request) {
        return ResponseEntity.ok(checkInService.createRoomTransferRequest(id, request));
    }
}
