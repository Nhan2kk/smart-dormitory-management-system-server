package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.FloorService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý tầng trong tòa nhà. */
@RestController
@RequestMapping("/management/floors")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.xem')")
public class FloorController {
    private final FloorService floorService;

    /** Tạo controller dùng service tầng. */
    public FloorController(FloorService floorService) {
        this.floorService = floorService;
    }

    /** Danh sách tầng theo tòa, trạng thái, từ khóa; phân trang. */
    @ReadRateLimit(key = "floor.getFloors")
    @PostMapping("/searchRequest")
    public ResponseEntity<PageResponse<FloorResponse>> getFloors(
            @Valid @RequestBody FloorSearchRequest request) {
        return ResponseEntity.ok(floorService.getFloors(
                request.page(), request.size(), request.buildingId(), request.status(),
                request.keyword(), request.gender(), request.sortBy(), request.sortDirection()));
    }

    /** Chi tiết một tầng. */
    @PostMapping("/detail")
    public ResponseEntity<FloorResponse> getFloorById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(floorService.getFloorById(request.id()));
    }

    /** Thêm tầng. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<FloorResponse> createFloor(@Valid @RequestBody FloorRequest request) {
        return ResponseEntity.ok(floorService.createFloor(request));
    }

    /** Cập nhật tầng. */
    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<FloorResponse> updateFloor(
            @Valid @RequestBody UpdateRequest<FloorRequest> request) {
        return ResponseEntity.ok(floorService.updateFloor(request.id(), request.data()));
    }

    /** Xóa tầng. */
    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<Void> deleteFloor(@Valid @RequestBody IdRequest request) {
        floorService.deleteFloor(request.id());
        return ResponseEntity.noContent().build();
    }
}
