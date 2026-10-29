package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.service.AssetService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/assets")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.xem')")
public class AssetController {
    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    @ReadRateLimit(key = "asset.searchAssets")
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
                request.status(),
                request.sortBy(),
                request.sortDirection()));
    }

    @PostMapping("/detail")
    public ResponseEntity<AssetResponse> getAssetById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(assetService.getAssetById(request.id()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetResponse> createAsset(@Valid @RequestBody AssetRequest request) {
        return ResponseEntity.ok(assetService.createAsset(request));
    }

    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetResponse> updateAsset(
            @Valid @RequestBody UpdateRequest<AssetRequest> request) {
        return ResponseEntity.ok(assetService.updateAsset(request.id(), request.data()));
    }

    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<Void> deleteAsset(@Valid @RequestBody IdRequest request) {
        assetService.deleteAsset(request.id());
        return ResponseEntity.noContent().build();
    }

    @ReadRateLimit(key = "asset.getMaintenanceHistory")
    @PostMapping("/maintenance-history/searchRequest")
    public ResponseEntity<List<AssetMaintenanceRecordResponse>> getMaintenanceHistory(
            @Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(assetService.getMaintenanceHistory(request.id()));
    }

    @PostMapping("/maintenance-history/create")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<AssetMaintenanceRecordResponse> addMaintenanceRecord(
            @Valid @RequestBody UpdateRequest<AssetMaintenanceRecordRequest> request) {
        return ResponseEntity.ok(assetService.addMaintenanceRecord(request.id(), request.data()));
    }
}
