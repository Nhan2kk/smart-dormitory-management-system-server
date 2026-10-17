package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.AssetCondition;
import fit.se.smartdormitorymanagementsystemserver.enums.AssetStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.AssetMaintenanceRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetMaintenanceRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssetService {
    private final AssetRepository assetRepository;
    private final AssetMaintenanceRecordRepository maintenanceRecordRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;

    public AssetService(
            AssetRepository assetRepository,
            AssetMaintenanceRecordRepository maintenanceRecordRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository) {
        this.assetRepository = assetRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssetResponse> getAssets(
            int page,
            int size,
            String keyword,
            String buildingId,
            String floorId,
            String roomId,
            String type,
            String conditionValue,
            String statusValue) {
        return getAssets(page, size, keyword, buildingId, floorId, roomId, type,
                conditionValue, statusValue, null, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<AssetResponse> getAssets(
            int page,
            int size,
            String keyword,
            String buildingId,
            String floorId,
            String roomId,
            String type,
            String conditionValue,
            String statusValue,
            String sortBy,
            String sortDirection) {
        validatePage(page, size);
        AssetCondition condition = parseCondition(conditionValue);
        AssetStatus status = parseStatus(statusValue);
        var pageable = PageRequest.of(page, size, FacilitySort.resolve(
                sortBy, sortDirection, Map.of(
                        "code", "code", "name", "name", "type", "type",
                        "condition", "condition", "status", "status")));
        Specification<Asset> specification = buildSpecification(
                normalize(keyword),
                normalize(buildingId),
                normalize(floorId),
                normalize(roomId),
                normalize(type),
                condition,
                status);
        return PageResponse.from(assetRepository.findAll(specification, pageable).map(AssetResponse::from));
    }

    @Transactional(readOnly = true)
    public AssetResponse getAssetById(String id) {
        return AssetResponse.from(findOrThrow(id));
    }

    @Transactional
    public AssetResponse createAsset(AssetRequest request) {
        if (assetRepository.existsByCodeIgnoreCase(request.code().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã tài sản đã tồn tại");
        }
        Asset asset = new Asset();
        applyRequest(asset, request);
        asset.setCreatedBy(currentUsername());
        asset.setUpdatedBy(currentUsername());
        return AssetResponse.from(assetRepository.save(asset));
    }

    @Transactional
    public AssetResponse updateAsset(String id, AssetRequest request) {
        Asset asset = findOrThrow(id);
        if (assetRepository.existsByCodeIgnoreCaseAndIdNot(request.code().trim(), id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã tài sản đã tồn tại");
        }
        applyRequest(asset, request);
        asset.setUpdatedBy(currentUsername());
        return AssetResponse.from(assetRepository.save(asset));
    }

    @Transactional
    public void deleteAsset(String id) {
        Asset asset = findOrThrow(id);
        List<AssetMaintenanceRecord> records =
                maintenanceRecordRepository.findByAssetIdOrderByMaintenanceDateDesc(id);
        maintenanceRecordRepository.deleteAll(records);
        assetRepository.delete(asset);
    }

    @Transactional(readOnly = true)
    public List<AssetMaintenanceRecordResponse> getMaintenanceHistory(String assetId) {
        findOrThrow(assetId);
        return maintenanceRecordRepository.findByAssetIdOrderByMaintenanceDateDesc(assetId).stream()
                .map(AssetMaintenanceRecordResponse::from)
                .toList();
    }

    /**
     * BQL tiếp nhận báo cáo tài sản hư hao (vd. sự cố khi nhận phòng): tài sản chuyển sang Bảo trì cho
     * tới khi xử lý xong.
     */
    @Transactional
    public void markUnderMaintenance(String assetId) {
        Asset asset = findOrThrow(assetId);
        if (asset.getCondition() == AssetCondition.MAINTENANCE) {
            return;
        }
        asset.setCondition(AssetCondition.MAINTENANCE);
        asset.setUpdatedBy(currentUsername());
        assetRepository.save(asset);
    }

    /**
     * Yêu cầu sửa chữa tài sản đã hoàn tất (sinh viên xác nhận hoặc hệ thống tự xác nhận): tài sản đang
     * Bảo trì trở về Tốt. Tình trạng khác do BQL tự đặt (vd. Hư hỏng) thì giữ nguyên.
     */
    @Transactional
    public void markRepairedGood(String assetId) {
        Asset asset = findOrThrow(assetId);
        if (asset.getCondition() != AssetCondition.MAINTENANCE) {
            return;
        }
        asset.setCondition(AssetCondition.GOOD);
        String username = currentUsername();
        asset.setUpdatedBy(username != null ? username : "system");
        assetRepository.save(asset);
    }

    @Transactional
    public AssetMaintenanceRecordResponse addMaintenanceRecord(
            String assetId, AssetMaintenanceRecordRequest request) {
        Asset asset = findOrThrow(assetId);
        AssetMaintenanceRecord record = new AssetMaintenanceRecord();
        record.setAsset(asset);
        record.setMaintenanceDate(request.maintenanceDate());
        record.setDescription(request.description());
        record.setCost(request.cost());
        record.setPerformedBy(request.performedBy());
        AssetMaintenanceRecord saved = maintenanceRecordRepository.save(record);
        asset.setCondition(AssetCondition.MAINTENANCE);
        asset.setUpdatedBy(currentUsername());
        assetRepository.save(asset);
        return AssetMaintenanceRecordResponse.from(saved);
    }

    private void applyRequest(Asset asset, AssetRequest request) {
        asset.setCode(request.code().trim());
        asset.setName(request.name().trim());
        asset.setType(request.type().trim());
        asset.setInUseDate(request.inUseDate());
        asset.setNotes(request.notes());

        Building building = resolveBuilding(request.buildingId());
        Floor floor = resolveFloor(request.floorId());
        Room room = resolveRoom(request.roomId());
        if (floor != null && building != null && !floor.getBuilding().getId().equals(building.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tầng không thuộc tòa đã chọn");
        }
        if (room != null && building != null && !room.getBuilding().getId().equals(building.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phòng không thuộc tòa đã chọn");
        }
        asset.setBuilding(building);
        asset.setFloor(floor);
        asset.setRoom(room);

        AssetCondition condition = parseCondition(request.condition());
        asset.setCondition(condition != null ? condition : AssetCondition.GOOD);
        AssetStatus status = parseStatus(request.status());
        asset.setStatus(status != null ? status : AssetStatus.ACTIVE);
    }

    private Building resolveBuilding(String buildingId) {
        if (buildingId == null || buildingId.isBlank()) {
            return null;
        }
        return buildingRepository
                .findById(buildingId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa"));
    }

    private Floor resolveFloor(String floorId) {
        if (floorId == null || floorId.isBlank()) {
            return null;
        }
        return floorRepository
                .findById(floorId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tầng"));
    }

    private Room resolveRoom(String roomId) {
        if (roomId == null || roomId.isBlank()) {
            return null;
        }
        return roomRepository
                .findById(roomId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy phòng"));
    }

    private Asset findOrThrow(String id) {
        return assetRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài sản"));
    }

    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null ? authentication.getName() : null;
    }

    private Specification<Asset> buildSpecification(
            String keyword,
            String buildingId,
            String floorId,
            String roomId,
            String type,
            AssetCondition condition,
            AssetStatus status) {
        Specification<Asset> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("code")), pattern),
                    cb.like(cb.lower(root.get("name")), pattern)));
        }
        if (buildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("building").get("id"), buildingId));
        }
        if (floorId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("floor").get("id"), floorId));
        }
        if (roomId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("room").get("id"), roomId));
        }
        if (type != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(cb.lower(root.get("type")), type.toLowerCase(Locale.ROOT)));
        }
        if (condition != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("condition"), condition));
        }
        if (status != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return specification;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private AssetCondition parseCondition(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return AssetCondition.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tình trạng tài sản không hợp lệ");
        }
    }

    private AssetStatus parseStatus(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return AssetStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái tài sản không hợp lệ");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
