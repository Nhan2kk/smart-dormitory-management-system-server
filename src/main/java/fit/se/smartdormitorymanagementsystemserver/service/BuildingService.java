package fit.se.smartdormitorymanagementsystemserver.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý tòa nhà. */
@Service
public class BuildingService {
    /** Cột tính toán của bảng tòa: số tầng, số phòng, tỉ lệ phòng có người (%). */
    private static final ComputedSort<Building> COMPUTED_SORT = new ComputedSort<Building>()
            .with("floors", (root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var floor = sub.from(Floor.class);
                return sub.select(cb.count(floor)).where(cb.equal(floor.get("building"), root));
            })
            .with("rooms", (root, query, cb) -> roomCount(root, query, cb))
            .with("occupancyRate", (root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var bed = sub.from(Bed.class);
                sub.select(cb.countDistinct(bed.get("room"))).where(
                        cb.equal(bed.get("room").get("floor").get("building"), root),
                        cb.equal(bed.get("status"), BedStatus.OCCUPIED));
                var rate = cb.quot(cb.prod(sub, 100.0), cb.nullif(roomCount(root, query, cb), 0L));
                return cb.coalesce(rate, 0.0);
            });

    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final FloorService floorService;

    /** Tạo dịch vụ tòa nhà. */
    public BuildingService(
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository,
            FloorService floorService) {
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.floorService = floorService;
    }

    /** Danh sách tòa theo từ khóa, trạng thái (sắp xếp mặc định). */
    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> getBuildings(int page, int size, String keyword, String statusValue) {
        return getBuildings(page, size, keyword, statusValue, null, null);
    }

    /** Danh sách tòa theo từ khóa, trạng thái, có sắp xếp; kèm số tầng, phòng, giường trống. */
    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> getBuildings(
            int page, int size, String keyword, String statusValue, String sortBy, String sortDirection) {
        return getBuildings(page, size, keyword, statusValue, sortBy, sortDirection,
                (root, query, cb) -> cb.conjunction());
    }

    /** Tòa sinh viên chuyển tới được: có ít nhất một phòng ở tầng hợp giới tính (xem {@link TransferGenderPolicy}). */
    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> getBuildingsForTransfer(
            int page, int size, String keyword, String statusValue, String sortBy, String sortDirection,
            Gender studentGender) {
        return getBuildings(page, size, keyword, statusValue, sortBy, sortDirection, (root, query, cb) -> {
            var sub = query.subquery(String.class);
            var room = sub.from(Room.class);
            sub.select(room.get("id")).where(
                    cb.equal(room.get("floor").get("building"), root),
                    TransferGenderPolicy.allowed(cb, room.get("floor"), studentGender));
            return cb.exists(sub);
        });
    }

    private PageResponse<BuildingResponse> getBuildings(
            int page, int size, String keyword, String statusValue, String sortBy, String sortDirection,
            Specification<Building> scope) {
        validatePage(page, size);
        String normalizedKeyword = normalize(keyword);
        BuildingStatus status = parseStatus(statusValue);
        var plan = COMPUTED_SORT.plan(buildSpecification(normalizedKeyword, status).and(scope), page, size, sortBy,
                sortDirection, () -> FacilitySort.resolve(sortBy, sortDirection, Map.of(
                        "name", "name", "baseRoomPrice", "baseRoomPrice", "status", "status",
                        "gender", "gender")));
        return PageResponse.from(
                buildingRepository.findAll(plan.specification(), plan.pageable()).map(this::toResponse));
    }

    /** Danh sách tòa như {@link #getBuildings(int, int, String, String, String, String)}, giới tính theo kỳ. */
    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> getBuildings(
            int page, int size, String keyword, String statusValue, String sortBy, String sortDirection,
            TermGenders termGenders) {
        PageResponse<BuildingResponse> result = getBuildings(page, size, keyword, statusValue, sortBy, sortDirection);
        if (!termGenders.hasOverrides()) {
            return result;
        }
        return new PageResponse<>(
                result.content().stream().map(response -> withTermGenders(response, termGenders)).toList(),
                result.page(), result.size(), result.totalElements(), result.totalPages(), result.first(),
                result.last());
    }

    /** Giới tính của tòa tính lại theo giới tính các tầng trong kỳ (cùng quy tắc với giới tính hiện tại). */
    private BuildingResponse withTermGenders(BuildingResponse response, TermGenders termGenders) {
        List<Gender> genders = floorRepository.findByBuildingId(response.id()).stream()
                .map(termGenders::of)
                .toList();
        if (genders.isEmpty()) {
            return response;
        }
        List<Gender> distinct = genders.stream().distinct().toList();
        List<Gender> zoned = distinct.stream().filter(Objects::nonNull).toList();
        String summary = zoned.isEmpty() ? null : zoned.size() > 1 ? "mixed" : zoned.get(0).toWireValue();
        String gender = distinct.size() == 1 && distinct.get(0) != null ? distinct.get(0).toWireValue() : null;
        return response.withGenders(summary, gender);
    }

    /** Chi tiết tòa nhà. */
    @Transactional(readOnly = true)
    public BuildingResponse getBuildingById(String id) {
        return toResponse(findOrThrow(id));
    }

    /** Thêm tòa nhà. */
    @Transactional
    public BuildingResponse createBuilding(BuildingRequest request) {
        Building building = new Building();
        applyRequest(building, request);
        Building saved = buildingRepository.save(building);
        applyGender(saved, request.gender());
        return toResponse(saved);
    }

    /** Cập nhật tòa nhà. */
    @Transactional
    public BuildingResponse updateBuilding(String id, BuildingRequest request) {
        Building building = findOrThrow(id);
        BigDecimal previousPrice = building.getBaseRoomPrice();
        applyRequest(building, request);
        // Lưu lại cùng số tiền không phải bản cập nhật giá mới: giữ nguyên giá riêng của tầng/phòng.
        boolean priceChanged = FacilityPricing.changed(previousPrice, request.baseRoomPrice());
        OffsetDateTime now = FacilityPricing.now();
        if (priceChanged) {
            building.setPriceUpdatedAt(now);
        } else {
            building.setBaseRoomPrice(previousPrice);
        }
        Building saved = buildingRepository.save(building);
        applyGender(saved, request.gender());
        if (priceChanged) {
            // Giá tòa mới nhất ghi đè mọi tầng và phòng của tòa.
            floorRepository.applyPriceToBuilding(saved.getId(), saved.getBaseRoomPrice(), PriceSource.BUILDING, now);
            roomRepository.applyPriceToBuilding(saved.getId(), saved.getBaseRoomPrice(), PriceSource.BUILDING, now);
        }
        return toResponse(saved);
    }

    /** Chỉnh phân khu từng tầng của tòa; trả về tòa sau khi đồng bộ giới tính cấp tòa. */
    @Transactional
    public BuildingResponse updateFloorGenders(String buildingId, Map<String, String> genderByFloorId) {
        Building building = findOrThrow(buildingId);
        floorService.updateFloorGenders(building, genderByFloorId);
        return toResponse(building);
    }

    /** Xóa tòa nhà chưa có tầng hoặc phòng. */
    @Transactional
    public void deleteBuilding(String id) {
        Building building = findOrThrow(id);
        if (floorRepository.countByBuildingId(id) > 0 || roomRepository.countByFloor_Building_Id(id) > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Không thể xóa tòa đang có tầng hoặc phòng, hãy vô hiệu hóa thay thế");
        }
        buildingRepository.delete(building);
    }

    /** Gán dữ liệu gửi lên vào tòa nhà. */
    private void applyRequest(Building building, BuildingRequest request) {
        building.setName(request.name().trim());
        building.setBaseRoomPrice(request.baseRoomPrice());
        BuildingStatus status = parseStatus(request.status());
        if (status != null) {
            building.setStatus(status);
        } else if (building.getStatus() == null) {
            building.setStatus(BuildingStatus.ACTIVE);
        }
    }

    /** Nam/nữ: áp cho mọi tầng của tòa (chặn nếu tầng đang có người ở với phân khu khác) và làm mặc định cho
     * tầng tạo mới. "by_floor": bỏ cấu hình cấp tòa, giữ nguyên phân khu từng tầng. null: không đổi. */
    private void applyGender(Building building, String value) {
        if (value == null) {
            return;
        }
        String normalized = value.trim();
        if (normalized.isEmpty() || "by_floor".equalsIgnoreCase(normalized) || "none".equalsIgnoreCase(normalized)) {
            building.setGender(null);
            buildingRepository.save(building);
            return;
        }
        Gender gender = Gender.parse(normalized);
        if (gender == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "gender phải là male, female hoặc by_floor");
        }
        floorService.applyGenderToBuilding(building, gender);
        building.setGender(gender);
        buildingRepository.save(building);
    }

    /** Số phòng của tòa (truy vấn con cho sắp xếp). */
    private static Subquery<Long> roomCount(Root<Building> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        var sub = query.subquery(Long.class);
        var room = sub.from(Room.class);
        return sub.select(cb.count(room)).where(cb.equal(room.get("floor").get("building"), root));
    }

    /** Tòa nhà kèm số tầng, phòng, phòng có người, giới tính và giường trống. */
    private BuildingResponse toResponse(Building building) {
        int floors = (int) floorRepository.countByBuildingId(building.getId());
        int rooms = (int) roomRepository.countByFloor_Building_Id(building.getId());
        int occupiedRooms = occupiedRoomsCount(building.getId());
        long freeBeds = bedRepository
                .countBedsByFloorInBuildings(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE, List.of(building.getId()))
                .stream()
                .mapToLong(row -> ((Number) row[2]).longValue())
                .sum();
        return BuildingResponse.from(
                building, floors, rooms, occupiedRooms, genderSummary(building.getId()), freeBeds);
    }

    /** "male"/"female" nếu mọi tầng đã phân khu cùng một giới tính, "mixed" nếu có cả tầng nam và nữ, null nếu
     * chưa tầng nào được phân khu. */
    private String genderSummary(String buildingId) {
        var genders = floorRepository.findByBuildingId(buildingId).stream()
                .map(Floor::getGender)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (genders.isEmpty()) {
            return null;
        }
        return genders.size() > 1 ? "mixed" : genders.get(0).toWireValue();
    }

    /** Số phòng của tòa đang có người ở. */
    private int occupiedRoomsCount(String buildingId) {
        List<Room> rooms = roomRepository.findByFloor_Building_Id(buildingId);
        int occupied = 0;
        for (Room room : rooms) {
            if (bedRepository.countByRoom_IdAndStatus(room.getId(), BedStatus.OCCUPIED) > 0) {
                occupied++;
            }
        }
        return occupied;
    }

    /** Tòa theo id; không thấy thì 404. */
    private Building findOrThrow(String id) {
        return buildingRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tòa"));
    }

    /** Điều kiện tìm tòa theo từ khóa và trạng thái. */
    private Specification<Building> buildSpecification(String keyword, BuildingStatus status) {
        Specification<Building> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and(
                    (root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern));
        }
        if (status != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return specification;
    }

    /** Chuỗi đã cắt khoảng trắng; rỗng thì null. */
    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private BuildingStatus parseStatus(String status) {
        if (status == null || status.isBlank() || status.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return BuildingStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái tòa không hợp lệ");
        }
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
