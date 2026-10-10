package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.FloorStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FloorService {
    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;

    public FloorService(
            FloorRepository floorRepository,
            BuildingRepository buildingRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository) {
        this.floorRepository = floorRepository;
        this.buildingRepository = buildingRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword) {
        return getFloors(page, size, buildingId, statusValue, keyword, null, null, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword,
            String sortBy, String sortDirection) {
        return getFloors(page, size, buildingId, statusValue, keyword, null, sortBy, sortDirection);
    }

    @Transactional(readOnly = true)
    public PageResponse<FloorResponse> getFloors(
            int page, int size, String buildingId, String statusValue, String keyword, String genderValue,
            String sortBy, String sortDirection) {
        validatePage(page, size);
        String normalizedKeyword = normalize(keyword);
        String normalizedBuildingId = normalize(buildingId);
        FloorStatus status = parseStatus(statusValue);
        var pageable = PageRequest.of(page, size, FacilitySort.resolve(
                sortBy, sortDirection, Map.of(
                        "name", "name", "symbol", "symbol", "baseRoomPrice", "baseRoomPrice",
                        "status", "status", "template", "template")));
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
        return PageResponse.from(floorRepository.findAll(specification, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public FloorResponse getFloorById(String id) {
        return toResponse(findOrThrow(id));
    }

    @Transactional
    public FloorResponse createFloor(FloorRequest request) {
        Floor floor = new Floor();
        applyRequest(floor, request);
        return toResponse(floorRepository.save(floor));
    }

    @Transactional
    public FloorResponse updateFloor(String id, FloorRequest request) {
        Floor floor = findOrThrow(id);
        applyRequest(floor, request);
        return toResponse(floorRepository.save(floor));
    }

    @Transactional
    public void deleteFloor(String id) {
        Floor floor = findOrThrow(id);
        if (roomRepository.countByFloorId(id) > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Không thể xóa tầng đang có phòng, hãy vô hiệu hóa thay thế");
        }
        floorRepository.delete(floor);
    }

    private void applyRequest(Floor floor, FloorRequest request) {
        Building building = buildingRepository
                .findById(request.buildingId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa"));
        floor.setName(request.name().trim());
        floor.setSymbol(request.symbol());
        floor.setBuilding(building);
        floor.setTemplate(request.template());
        floor.setBaseRoomPrice(request.baseRoomPrice());
        if (request.gender() == null && floor.getId() == null) {
            // Tầng tạo mới không chọn phân khu → theo giới tính của tòa (nếu tòa chỉ dành cho nam/nữ).
            floor.setGender(building.getGender());
        } else {
            applyGender(floor, request.gender());
        }
        if (building.getGender() != null && floor.getGender() != building.getGender()) {
            // Tầng phân khu khác tòa → tòa chuyển sang "phân khu theo từng tầng".
            building.setGender(null);
            buildingRepository.save(building);
        }
        FloorStatus status = parseStatus(request.status());
        if (status != null) {
            floor.setStatus(status);
        } else if (floor.getStatus() == null) {
            floor.setStatus(FloorStatus.ACTIVE);
        }
    }

    /** Gán tầng cho nam/nữ. `null` = giữ nguyên, "" hoặc "none" = bỏ phân khu. Không cho đổi khi tầng đang có
     * sinh viên ở hoặc giữ chỗ (tránh ở lẫn giới tính). */
    private void applyGender(Floor floor, String value) {
        if (value == null) {
            return;
        }
        Gender gender = null;
        if (!value.isBlank() && !"none".equalsIgnoreCase(value.trim())) {
            gender = Gender.parse(value);
            if (gender == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "gender phải là male hoặc female");
            }
        }
        if (floor.getId() != null && floor.getGender() != gender && inUse(floor)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Tầng đang có sinh viên ở hoặc giữ chỗ, không thể đổi giới tính");
        }
        floor.setGender(gender);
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
                            + " đang có sinh viên ở hoặc giữ chỗ với phân khu khác");
        }
        floors.forEach(floor -> floor.setGender(gender));
        floorRepository.saveAll(floors);
    }

    private boolean inUse(Floor floor) {
        List<String> roomIds = roomRepository.findByFloorId(floor.getId()).stream().map(Room::getId).toList();
        return !roomIds.isEmpty()
                && (bedRepository.countByStatusAndRoomIdIn(BedStatus.OCCUPIED, roomIds) > 0
                        || bedRepository.countByStatusAndRoomIdIn(BedStatus.RESERVED, roomIds) > 0);
    }

    private FloorResponse toResponse(Floor floor) {
        List<Room> rooms = roomRepository.findByFloorId(floor.getId());
        int roomCount = rooms.size();
        if (rooms.isEmpty()) {
            return FloorResponse.from(floor, 0, 0, 0);
        }
        List<String> roomIds = rooms.stream().map(Room::getId).toList();
        int totalBeds = (int) bedRepository.countByRoomIdIn(roomIds);
        int occupiedBeds = (int) bedRepository.countByStatusAndRoomIdIn(BedStatus.OCCUPIED, roomIds);
        return FloorResponse.from(floor, roomCount, totalBeds, occupiedBeds);
    }

    private Floor findOrThrow(String id) {
        return floorRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tầng"));
    }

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

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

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

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
