package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.FloorStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý tầng trong tòa nhà. */
@Service
public class FloorService {
    /** Gợi ý khi không đổi được giới tính hiện tại vì tầng còn người. */
    private static final String TERM_HINT =
            ". Muốn đổi cho kỳ sau, hãy đặt giới tính theo kỳ lưu trú (áp dụng khi kỳ đó bắt đầu)";

    /** Cột tính toán của bảng tầng: số phòng và số giường của tầng. */
    private static final ComputedSort<Floor> COMPUTED_SORT = new ComputedSort<Floor>()
            .with("rooms", (root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var room = sub.from(Room.class);
                return sub.select(cb.count(room)).where(cb.equal(room.get("floor"), root));
            })
            .with("beds", (root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var bed = sub.from(Bed.class);
                return sub.select(cb.count(bed)).where(cb.equal(bed.get("room").get("floor"), root));
            });

    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final TermGenderService termGenderService;

    /** Tạo dịch vụ tầng. */
    public FloorService(
            FloorRepository floorRepository,
            BuildingRepository buildingRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository,
            TermGenderService termGenderService) {
        this.floorRepository = floorRepository;
        this.buildingRepository = buildingRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.termGenderService = termGenderService;
    }

    /** Danh sách tầng theo tòa, trạng thái, từ khóa (sắp xếp mặc định). */
    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword) {
        return getFloors(page, size, buildingId, statusValue, keyword, null, null, null);
    }

    /** Danh sách tầng theo tòa, trạng thái, từ khóa, có sắp xếp. */
    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword,
            String sortBy, String sortDirection) {
        return getFloors(page, size, buildingId, statusValue, keyword, null, sortBy, sortDirection);
    }

    /** Danh sách tầng theo tòa, trạng thái, từ khóa, giới tính, có sắp xếp; kèm số phòng và giường. */
    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword, String genderValue,
            String sortBy, String sortDirection) {
        validatePage(page, size);
        String normalizedKeyword = normalize(keyword);
        String normalizedBuildingId = normalize(buildingId);
        FloorStatus status = parseStatus(statusValue);
        Specification<Floor> specification =
                buildSpecification(normalizedBuildingId, status, normalizedKeyword);
        String gender = normalize(genderValue);
        if (gender != null && !"all".equalsIgnoreCase(gender)) {
            if ("none".equalsIgnoreCase(gender)) {
                specification = specification.and((root, query, cb) -> cb.isNull(root.get("gender")));
            } else {
                Gender parsed = Gender.parse(gender);
                if (parsed == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "gender phải là male, female hoặc none");
                }
                specification = specification.and((root, query, cb) -> cb.equal(root.get("gender"), parsed));
            }
        }
        var plan = COMPUTED_SORT.plan(specification, page, size, sortBy, sortDirection,
                () -> FacilitySort.resolve(sortBy, sortDirection, Map.of(
                        "name", "name", "symbol", "symbol", "baseRoomPrice", "baseRoomPrice",
                        "status", "status", "template", "template",
                        "buildingName", "building.name", "gender", "gender")));
        return PageResponse.from(
                floorRepository.findAll(plan.specification(), plan.pageable()).map(this::toResponse));
    }

    /** Danh sách tầng như {@link #getFloors(int, int, String, String, String, String, String)}, giới tính theo kỳ. */
    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloorsForTerm(
            int page, int size, String buildingId, String statusValue, String keyword,
            String sortBy, String sortDirection, TermGenders termGenders) {
        PageResponse<FloorResponse> result =
                getFloors(page, size, buildingId, statusValue, keyword, null, sortBy, sortDirection);
        if (!termGenders.hasOverrides()) {
            return result;
        }
        return new PageResponse<>(
                result.content().stream()
                        .map(response -> {
                            Gender gender = termGenders.of(response.id(), Gender.parse(response.gender()));
                            return response.withGender(gender == null ? null : gender.toWireValue());
                        })
                        .toList(),
                result.page(), result.size(), result.totalElements(), result.totalPages(), result.first(),
                result.last());
    }

    /** Chi tiết tầng. */
    @Transactional(readOnly = true)
    public FloorResponse getFloorById(String id) {
        return toResponse(findOrThrow(id));
    }

    /** Thêm tầng vào tòa. */
    @Transactional
    public FloorResponse createFloor(FloorRequest request) {
        Floor floor = new Floor();
        applyRequest(floor, request);
        return toResponse(floorRepository.save(floor));
    }

    /** Cập nhật tầng; không đổi giới tính khi tầng đang có người ở. */
    @Transactional
    public FloorResponse updateFloor(String id, FloorRequest request) {
        Floor floor = findOrThrow(id);
        boolean priceChanged = applyRequest(floor, request);
        Floor saved = floorRepository.save(floor);
        if (priceChanged) {
            // Giá tầng mới nhất ghi đè mọi phòng của tầng (kể cả phòng đang có giá riêng).
            roomRepository.applyPriceToFloor(
                    saved.getId(), saved.getBaseRoomPrice(), PriceSource.FLOOR, saved.getPriceUpdatedAt());
        }
        return toResponse(saved);
    }

    /** Xóa tầng chưa có phòng. */
    @Transactional
    public void deleteFloor(String id) {
        Floor floor = findOrThrow(id);
        if (roomRepository.countByFloorId(id) > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Không thể xóa tầng đang có phòng, hãy vô hiệu hóa thay thế");
        }
        termGenderService.deleteForFloor(id);
        floorRepository.delete(floor);
    }

    /** Gán dữ liệu gửi lên vào tầng (tòa phải tồn tại); trả về true nếu tầng đã có mà giá đổi (cần áp xuống phòng). */
    private boolean applyRequest(Floor floor, FloorRequest request) {
        Building building = buildingRepository
                .findById(request.buildingId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa"));
        boolean buildingChanged = floor.getBuilding() == null
                || !floor.getBuilding().getId().equals(building.getId());
        floor.setName(request.name().trim());
        floor.setSymbol(request.symbol());
        floor.setBuilding(building);
        floor.setTemplate(request.template());
        boolean priceChanged = applyPrice(floor, building, request.baseRoomPrice());
        // Phân khu giới tính chỉ chỉnh ở quản lý tòa (updateFloorGenders); màn quản lý tầng chỉ thừa kế:
        // tầng mới / tầng chuyển sang tòa khác nhận giới tính của tòa, còn lại giữ nguyên (bỏ qua request.gender).
        if (buildingChanged) {
            assignGender(floor, building.getGender());
        }
        FloorStatus status = parseStatus(request.status());
        if (status != null) {
            floor.setStatus(status);
        } else if (floor.getStatus() == null) {
            floor.setStatus(FloorStatus.ACTIVE);
        }
        return priceChanged;
    }

    /**
     * Giá tầng. Tầng mới: không nhập hoặc nhập bằng giá tòa → theo tòa; khác → giá riêng. Tầng đã có: chỉ khi số tiền
     * khác giá đang áp dụng mới là bản cập nhật mới (giá riêng, áp xuống phòng); bằng hoặc không gửi → giữ nguyên.
     */
    private boolean applyPrice(Floor floor, Building building, BigDecimal requested) {
        OffsetDateTime now = FacilityPricing.now();
        if (floor.getId() == null) {
            if (FacilityPricing.changed(building.getBaseRoomPrice(), requested)) {
                FacilityPricing.setOwnPrice(floor, requested, now);
            } else {
                FacilityPricing.inheritBuilding(floor, building, now);
            }
            return false;
        }
        if (FacilityPricing.changed(FacilityPricing.effectiveFloorPrice(floor), requested)) {
            FacilityPricing.setOwnPrice(floor, requested, now);
            return true;
        }
        return false;
    }

    /** Gán tầng cho nam/nữ (null = bỏ phân khu). Không cho đổi khi tầng đang có sinh viên ở hoặc giữ chỗ
     * (tránh ở lẫn giới tính), hoặc khi kỳ sau đang theo giới tính mặc định đã có sinh viên khác giới đăng ký. */
    private void assignGender(Floor floor, Gender gender) {
        if (floor.getId() != null && floor.getGender() != gender && inUse(floor)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    floor.getName() + " đang có sinh viên ở hoặc giữ chỗ, không thể đổi giới tính" + TERM_HINT);
        }
        if (floor.getGender() != gender) {
            Map<Floor, Gender> change = new HashMap<>();
            change.put(floor, gender);
            requireNoUpcomingConflicts(change);
        }
        floor.setGender(gender);
    }

    /**
     * Đổi giới tính mặc định không được làm sai đơn đã có của kỳ chưa bắt đầu mà tầng đang theo mặc định (kỳ không
     * đặt giới tính riêng cho tầng). Muốn đổi thì đặt giới tính theo kỳ cho kỳ đó trước để giữ phân khu của kỳ.
     */
    private void requireNoUpcomingConflicts(Map<Floor, Gender> changes) {
        List<String> blocked = new ArrayList<>();
        changes.forEach((floor, gender) -> {
            List<String> terms = termGenderService.upcomingConflicts(floor, gender);
            if (!terms.isEmpty()) {
                blocked.add(floor.getName() + " (" + String.join(", ", terms) + ")");
            }
        });
        if (!blocked.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    String.join(", ", blocked) + " đã có sinh viên khác giới tính đăng ký cho kỳ sau theo giới tính"
                            + " mặc định. Hãy đặt giới tính theo kỳ cho kỳ đó trước khi đổi giới tính mặc định");
        }
    }

    /** "male" | "female" | "none"/"" (bỏ phân khu). */
    private static Gender parseFloorGender(String value) {
        if (value == null || value.isBlank() || "none".equalsIgnoreCase(value.trim())) {
            return null;
        }
        Gender gender = Gender.parse(value);
        if (gender == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "gender phải là male, female hoặc none");
        }
        return gender;
    }

    /**
     * Chỉnh phân khu từng tầng của 1 tòa (từ màn quản lý tòa). Kiểm tra hết trước khi lưu để không đổi dở dang;
     * sau đó đồng bộ giới tính cấp tòa: mọi tầng cùng nam/nữ → tòa nam/nữ, ngược lại → phân khu theo từng tầng.
     */
    @Transactional
    public void updateFloorGenders(Building building, Map<String, String> genderByFloorId) {
        List<Floor> floors = floorRepository.findByBuildingId(building.getId());
        Map<String, Floor> byId = new HashMap<>();
        floors.forEach(floor -> byId.put(floor.getId(), floor));
        Map<Floor, Gender> changes = new LinkedHashMap<>();
        genderByFloorId.forEach((floorId, value) -> {
            Floor floor = byId.get(floorId);
            if (floor == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Tầng không thuộc tòa " + building.getName());
            }
            Gender gender = parseFloorGender(value);
            if (floor.getGender() != gender) {
                changes.put(floor, gender);
            }
        });
        List<String> blocked = changes.keySet().stream().filter(this::inUse).map(Floor::getName).toList();
        if (!blocked.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    String.join(", ", blocked) + " đang có sinh viên ở hoặc giữ chỗ, không thể đổi giới tính"
                            + TERM_HINT);
        }
        requireNoUpcomingConflicts(changes);
        changes.forEach(Floor::setGender);
        floorRepository.saveAll(changes.keySet());

        List<Gender> genders = floors.stream().map(Floor::getGender).distinct().toList();
        building.setGender(genders.size() == 1 ? genders.get(0) : null);
        buildingRepository.save(building);
    }

    /** Áp 1 giới tính cho mọi tầng của tòa. Kiểm tra hết trước khi đổi để không đổi dở dang. */
    @Transactional
    public void applyGenderToBuilding(Building building, Gender gender) {
        List<Floor> floors = floorRepository.findByBuildingId(building.getId());
        List<String> blocked = floors.stream()
                .filter(floor -> floor.getGender() != gender && inUse(floor))
                .map(Floor::getName)
                .toList();
        if (!blocked.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Không thể áp giới tính cho cả tòa: " + String.join(", ", blocked)
                            + " đang có sinh viên ở hoặc giữ chỗ với phân khu khác" + TERM_HINT);
        }
        Map<Floor, Gender> changes = new LinkedHashMap<>();
        floors.stream().filter(floor -> floor.getGender() != gender).forEach(floor -> changes.put(floor, gender));
        requireNoUpcomingConflicts(changes);
        floors.forEach(floor -> floor.setGender(gender));
        floorRepository.saveAll(floors);
    }

    /** Tầng có giường đang có người hoặc giữ chỗ. */
    private boolean inUse(Floor floor) {
        List<String> roomIds = roomRepository.findByFloorId(floor.getId()).stream().map(Room::getId).toList();
        return !roomIds.isEmpty()
                && (bedRepository.countByStatusAndRoom_IdIn(BedStatus.OCCUPIED, roomIds) > 0
                        || bedRepository.countByStatusAndRoom_IdIn(BedStatus.RESERVED, roomIds) > 0);
    }

    /** Tầng kèm số phòng, tổng giường và giường có người. */
    private FloorResponse toResponse(Floor floor) {
        List<Room> rooms = roomRepository.findByFloorId(floor.getId());
        int roomCount = rooms.size();
        if (rooms.isEmpty()) {
            return FloorResponse.from(floor, 0, 0, 0);
        }
        List<String> roomIds = rooms.stream().map(Room::getId).toList();
        int totalBeds = (int) bedRepository.countByRoom_IdIn(roomIds);
        int occupiedBeds = (int) bedRepository.countByStatusAndRoom_IdIn(BedStatus.OCCUPIED, roomIds);
        return FloorResponse.from(floor, roomCount, totalBeds, occupiedBeds);
    }

    /** Tầng theo id; không thấy thì 404. */
    private Floor findOrThrow(String id) {
        return floorRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tầng"));
    }

    /** Điều kiện tìm tầng theo tòa, trạng thái, từ khóa. */
    private Specification<Floor> buildSpecification(String buildingId, FloorStatus status, String keyword) {
        Specification<Floor> specification = (root, query, cb) -> cb.conjunction();
        if (buildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("building").get("id"), buildingId));
        }
        if (status != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("symbol")), pattern)));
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
    private FloorStatus parseStatus(String status) {
        if (status == null || status.isBlank() || status.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return FloorStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái tầng không hợp lệ");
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
