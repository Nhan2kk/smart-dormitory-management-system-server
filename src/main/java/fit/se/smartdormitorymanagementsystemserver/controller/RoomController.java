package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedStatusChangeRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomBatchDeleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy.Deletability;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý phòng và giường. */
@RestController
@RequestMapping("/management/rooms")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.xem')")
public class RoomController {
    private final RoomService roomService;

    /** Tạo controller dùng service phòng. */
    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    /** Tìm phòng theo tòa, tầng, trạng thái, giới tính, từ khóa; phân trang. */
    @ReadRateLimit(key = "room.searchRooms")
    @PostMapping({"/searchRequest", "/search"})
    public ResponseEntity<PageResponse<RoomResponse>> searchRooms(
            @Valid @RequestBody RoomSearchRequest request) {
        return ResponseEntity.ok(roomService.getRooms(
                request.page(),
                request.size(),
                request.keyword(),
                request.buildingId(),
                request.floorId(),
                request.status(),
                request.sortBy(),
                request.sortDirection()));
    }

    /** Sinh viên đang ở phòng (giường OCCUPIED), kèm mã giường. */
    @ReadRateLimit(key = "room.getRoomResidents")
    @PostMapping("/residents")
    public ResponseEntity<List<RoomResidentResponse>> getRoomResidents(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(roomService.residents(request.id()));
    }

    /** Chi tiết một phòng kèm giường. */
    @PostMapping("/detail")
    public ResponseEntity<RoomResponse> getRoomById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(roomService.getRoomById(request.id()));
    }

    /** Thêm phòng và tạo giường theo sức chứa. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody RoomRequest request) {
        return ResponseEntity.ok(roomService.createRoom(request));
    }

    /** Cập nhật phòng. */
    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> updateRoom(
            @Valid @RequestBody UpdateRequest<RoomRequest> request) {
        return ResponseEntity.ok(roomService.updateRoom(request.id(), request.data()));
    }

    /** Xóa phòng. */
    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<Void> deleteRoom(@Valid @RequestBody IdRequest request) {
        roomService.deleteRoom(request.id());
        return ResponseEntity.noContent().build();
    }

    /** Phòng có xóa được không và lý do nếu không (đang có người ở, có hóa đơn...). */
    @PostMapping("/deletability")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public Deletability deletability(@Valid @RequestBody IdRequest request) {
        return roomService.deletability(request.id());
    }

    /** Xóa nhiều phòng; trả danh sách đã xóa và bị bỏ qua kèm lý do. */
    @PostMapping("/delete-batch")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public RoomService.BatchDeletion deleteBatch(@Valid @RequestBody RoomBatchDeleteRequest request) {
        return roomService.deleteBatch(request.ids());
    }

    /** Đổi trạng thái một giường (trống, bảo trì, khóa). */
    @PostMapping("/beds/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> updateBed(
            @Valid @RequestBody BedStatusChangeRequest request) {
        return ResponseEntity.ok(roomService.updateBedStatus(
                request.roomId(), request.bedId(),
                new BedUpdateRequest(request.status(), request.studentId())));
    }
}
