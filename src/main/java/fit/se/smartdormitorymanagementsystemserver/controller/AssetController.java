package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AssetService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/assets")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.xem')")
public class AssetController {
    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<AssetResponse>> getAssets(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String floorId,
            @RequestParam(required = false) String roomId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String condition,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(assetService.getAssets(
                page, size, keyword, buildingId, floorId, roomId, type, condition, status));
    }

    @PostMapping({"/searchRequest", "/search"})
    public ResponseEntity<PageResponse<AssetResponse>> searchAssets(
            @Valid @RequestBody AssetSearchRequest request) {
        return ResponseEntity.ok(assetService.getAssets(
                request.page(),
                request.size(),
                request.keyword(),
                request.buildingId(),
                request.floorId(),
                request.roomId(),
                request.type(),
                request.condition(),
                request.status()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AssetResponse> getAssetById(@PathVariable String id) {
        return ResponseEntity.ok(assetService.getAssetById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetResponse> createAsset(@Valid @RequestBody AssetRequest request) {
        return ResponseEntity.ok(assetService.createAsset(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetResponse> updateAsset(
            @PathVariable String id, @Valid @RequestBody AssetRequest request) {
        return ResponseEntity.ok(assetService.updateAsset(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<Void> deleteAsset(@PathVariable String id) {
        assetService.deleteAsset(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/maintenance-history")
    public ResponseEntity<List<AssetMaintenanceRecordResponse>> getMaintenanceHistory(
            @PathVariable String id) {
        return ResponseEntity.ok(assetService.getMaintenanceHistory(id));
    }

    @PostMapping("/{id}/maintenance-history")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetMaintenanceRecordResponse> addMaintenanceRecord(
            @PathVariable String id, @Valid @RequestBody AssetMaintenanceRecordRequest request) {
        return ResponseEntity.ok(assetService.addMaintenanceRecord(id, request));
    }
}
