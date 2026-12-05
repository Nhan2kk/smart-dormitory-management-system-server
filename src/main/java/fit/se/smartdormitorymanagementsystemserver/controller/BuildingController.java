package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingFloorGenderRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.TermFloorGenderQuery;
import fit.se.smartdormitorymanagementsystemserver.dto.building.TermFloorGenderRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.TermFloorGenderResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.building.TermGenderStayTermResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.BuildingService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.TermGenderService;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý tòa nhà. */
@RestController
@RequestMapping("/management/buildings")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.xem')")
public class BuildingController {
    private final BuildingService buildingService;
    private final TermGenderService termGenderService;
    private final CurrentUserService currentUserService;

    /** Tạo controller dùng service tòa nhà. */
    public BuildingController(
            BuildingService buildingService,
            TermGenderService termGenderService,
            CurrentUserService currentUserService) {
        this.buildingService = buildingService;
        this.termGenderService = termGenderService;
        this.currentUserService = currentUserService;
    }

    /** Danh sách tòa nhà theo từ khóa, trạng thái, giới tính; phân trang. */
    @ReadRateLimit(key = "building.getBuildings")
    @PostMapping("/searchRequest")
    public ResponseEntity<PageResponse<BuildingResponse>> getBuildings(
            @Valid @RequestBody BuildingSearchRequest request) {
        return ResponseEntity.ok(buildingService.getBuildings(
                request.page(), request.size(), request.keyword(), request.status(),
                request.sortBy(), request.sortDirection()));
    }

    /** Chi tiết một tòa nhà. */
    @PostMapping("/detail")
    public ResponseEntity<BuildingResponse> getBuildingById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(buildingService.getBuildingById(request.id()));
    }

    /** Thêm tòa nhà. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.quan_ly')")
    public ResponseEntity<BuildingResponse> createBuilding(@Valid @RequestBody BuildingRequest request) {
        return ResponseEntity.ok(buildingService.createBuilding(request));
    }

    /** Cập nhật tòa nhà. */
    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.quan_ly')")
    public ResponseEntity<BuildingResponse> updateBuilding(
            @Valid @RequestBody UpdateRequest<BuildingRequest> request) {
        return ResponseEntity.ok(buildingService.updateBuilding(request.id(), request.data()));
    }

    /** Phân khu giới tính từng tầng của tòa — chỉ chỉnh ở đây, màn quản lý tầng chỉ thừa kế. */
    @PostMapping("/floor-genders")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.quan_ly')")
    public ResponseEntity<BuildingResponse> updateFloorGenders(
            @Valid @RequestBody BuildingFloorGenderRequest request) {
        Map<String, String> genders = new LinkedHashMap<>();
        request.floors().forEach(item -> genders.put(item.floorId(), item.gender()));
        return ResponseEntity.ok(buildingService.updateFloorGenders(request.buildingId(), genders));
    }

    /** Kỳ lưu trú chưa bắt đầu, để chọn khi đặt giới tính theo kỳ. */
    @PostMapping("/term-floor-genders/terms")
    public ResponseEntity<List<TermGenderStayTermResponse>> termGenderStayTerms() {
        return ResponseEntity.ok(termGenderService.upcomingTerms());
    }

    /** Giới tính các tầng của tòa trong một kỳ lưu trú (mặc định, đặt riêng cho kỳ, áp dụng). */
    @PostMapping("/term-floor-genders")
    public ResponseEntity<TermFloorGenderResponse> termFloorGenders(@Valid @RequestBody TermFloorGenderQuery request) {
        return ResponseEntity.ok(termGenderService.get(request.stayTermId(), request.buildingId()));
    }

    /**
     * Đặt giới tính các tầng của tòa cho kỳ chưa bắt đầu. Không phụ thuộc người đang ở kỳ hiện tại; có hiệu lực cho
     * đăng ký vào đợt của kỳ đó ngay, và thành giới tính hiện tại của tầng khi kỳ bắt đầu.
     */
    @PostMapping("/term-floor-genders/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.quan_ly')")
    public ResponseEntity<TermFloorGenderResponse> updateTermFloorGenders(
            @Valid @RequestBody TermFloorGenderRequest request) {
        Map<String, String> genders = new LinkedHashMap<>();
        request.floors().forEach(item -> genders.put(item.floorId(), item.gender()));
        return ResponseEntity.ok(termGenderService.update(request.stayTermId(), request.buildingId(), genders,
                currentUserService.getCurrentUser().getUsername()));
    }

    /** Xóa tòa nhà. */
    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('toa_nha.quan_ly')")
    public ResponseEntity<Void> deleteBuilding(@Valid @RequestBody IdRequest request) {
        buildingService.deleteBuilding(request.id());
        return ResponseEntity.noContent().build();
    }
}
