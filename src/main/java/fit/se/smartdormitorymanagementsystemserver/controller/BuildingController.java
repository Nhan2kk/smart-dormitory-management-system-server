package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingFloorGenderRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.service.BuildingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/buildings")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.xem')")
public class BuildingController {
    private final BuildingService buildingService;

    public BuildingController(BuildingService buildingService) {
        this.buildingService = buildingService;
    }

    @ReadRateLimit(key = "building.getBuildings")
    @PostMapping("/searchRequest")
    public ResponseEntity<PageResponse<BuildingResponse>> getBuildings(
            @Valid @RequestBody BuildingSearchRequest request) {
        return ResponseEntity.ok(buildingService.getBuildings(
                request.page(), request.size(), request.keyword(), request.status(),
                request.sortBy(), request.sortDirection()));
    }

    @PostMapping("/detail")
    public ResponseEntity<BuildingResponse> getBuildingById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(buildingService.getBuildingById(request.id()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<BuildingResponse> createBuilding(@Valid @RequestBody BuildingRequest request) {
        return ResponseEntity.ok(buildingService.createBuilding(request));
    }

    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<BuildingResponse> updateBuilding(
            @Valid @RequestBody UpdateRequest<BuildingRequest> request) {
        return ResponseEntity.ok(buildingService.updateBuilding(request.id(), request.data()));
    }

    /** Phân khu giới tính từng tầng của tòa — chỉ chỉnh ở đây, màn quản lý tầng chỉ thừa kế. */
    @PostMapping("/floor-genders")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<BuildingResponse> updateFloorGenders(
            @Valid @RequestBody BuildingFloorGenderRequest request) {
        java.util.Map<String, String> genders = new java.util.LinkedHashMap<>();
        request.floors().forEach(item -> genders.put(item.floorId(), item.gender()));
        return ResponseEntity.ok(buildingService.updateFloorGenders(request.buildingId(), genders));
    }

    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<Void> deleteBuilding(@Valid @RequestBody IdRequest request) {
        buildingService.deleteBuilding(request.id());
        return ResponseEntity.noContent().build();
    }
}
