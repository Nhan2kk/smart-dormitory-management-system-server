package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.stream.Collectors;
import java.util.function.Function;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResidentResponse;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotIncidentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTypeRepository;
import fit.se.smartdormitorymanagementsystemserver.models.RoomType;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy.Deletability;
import java.util.ArrayList;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomService {
    private final EntityReferenceResolver references;
    private final RoomRepository roomRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final IotDeviceRepository iotDeviceRepository;
    private final IotIncidentRepository iotIncidentRepository;

    @Autowired
    private RoomUtilityService roomUtilities;

    @Autowired
    private RoomDeletionPolicy deletionPolicy;

    @Autowired
    private AuditLogService audit;

    @Autowired
    private RoomTypeRepository roomTypes;

    /** Kết quả xóa hàng loạt: phòng đã xóa và phòng bị chặn kèm lý do. */
    public record BatchDeletion(List<String> deleted, List<Deletability> blocked) {}

    public RoomService(EntityReferenceResolver references,
            RoomRepository roomRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            IotDeviceRepository iotDeviceRepository, IotIncidentRepository iotIncidentRepository) {
        this.references = references;
        this.roomRepository = roomRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.iotDeviceRepository = iotDeviceRepository;
        this.iotIncidentRepository = iotIncidentRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue) {
        return getRooms(page, size, keyword, buildingId, floorId, statusValue, null, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue,
            String sortBy, String sortDirection) {
        return getRooms(page, size, keyword, buildingId, floorId, statusValue, sortBy, sortDirection, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue,
            String sortBy, String sortDirection, String roomTypeId) {
        validatePage(page, size);
        String normalizedKeyword = normalize(keyword);
        String normalizedBuildingId = normalize(buildingId);
        String normalizedFloorId = normalize(floorId);
        RoomStatus status = parseStatus(statusValue);
        var pageable = PageRequest.of(page, size, FacilitySort.resolve(
                sortBy, sortDirection, Map.of(
                        "code", "code", "type", "type", "capacity", "capacity",
                        "price", "price", "status", "status")));
        Specification<Room> specification = buildSpecification(
                normalizedKeyword, normalizedBuildingId, normalizedFloorId, status);
        if (!isBlank(roomTypeId)) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("roomType").get("id"), roomTypeId));
        }
        return PageResponse.from(roomRepository.findAll(specification, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoomById(String id) {
        return toResponse(findOrThrow(id));
    }

    @Transactional
    public RoomResponse createRoom(RoomRequest request) {
        if (roomRepository.existsByCodeIgnoreCase(request.code().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã phòng đã tồn tại");
        }
        Room room = new Room();
        applyRequest(room, request, true);
        Room saved = roomRepository.save(room);
        generateBeds(saved, saved.getCapacity());
        return toResponse(roomRepository.save(saved));
    }

    @Transactional
    public RoomResponse updateRoom(String id, RoomRequest request) {
        Room room = findOrThrow(id);
        if (roomRepository.existsByCodeIgnoreCaseAndIdNot(request.code().trim(), id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã phòng đã tồn tại");
        }
        applyRequest(room, request, false);
        resizeBeds(room, room.getCapacity());
        return toResponse(roomRepository.save(room));
    }

    @Transactional(readOnly = true)
    public Deletability deletability(String id) {
        findOrThrow(id);
        return deletionPolicy.inspect(id);
    }

    /** Chỉ xóa cứng phòng chưa phát sinh dữ liệu; không gỡ lịch sử nghiệp vụ/IoT để vượt điều kiện. */
    @Transactional
    public void deleteRoom(String id) {
        Room room = roomRepository.findUtilityLockedById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
        Deletability usage = deletionPolicy.inspect(id);
        if (!usage.deletable()) {
            throw new ApiException(HttpStatus.CONFLICT, "Phòng đã phát sinh dữ liệu nên không thể xóa",
                    "ROOM_IN_USE", null, usage.usages());
        }
        roomUtilities.prepareRoomDeletion(id);
        iotDeviceRepository.releaseRoom(id);
        roomRepository.delete(room);
        roomRepository.flush();
        audit.recordSuccessAfterCommit("FACILITY", "ROOM_DELETED", "Xóa phòng chưa phát sinh dữ liệu",
                "ROOM", id, room.getCode(), null, null, null, Map.of());
    }

    @Transactional
    public BatchDeletion deleteBatch(List<String> ids) {
        List<String> deleted = new ArrayList<>();
        List<Deletability> blocked = new ArrayList<>();
        // Khóa theo thứ tự id ổn định để hai lần xóa hàng loạt chồng nhau không deadlock.
        for (String id : ids.stream().distinct().sorted().toList()) {
            if (roomRepository.findUtilityLockedById(id).isEmpty()) {
                blocked.add(new Deletability(id, false, List.of(), "ROOM_NOT_FOUND"));
                continue;
            }
            Deletability usage = deletionPolicy.inspect(id);
            if (usage.deletable()) {
                deleteRoom(id);
                deleted.add(id);
            } else {
                blocked.add(usage);
            }
        }
        return new BatchDeletion(deleted, blocked);
    }

    @Transactional
    public RoomResponse updateBedStatus(String roomId, String bedId, BedUpdateRequest request) {
        Room room = findOrThrow(roomId);
        Bed bed = bedRepository
                .findById(bedId)
                .filter(b -> b.getRoom().getId().equals(roomId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy giường"));

        BedStatus status = parseBedStatus(request.status());
        String nextStudentId = status == BedStatus.OCCUPIED ? request.studentId() : null;
        if (bed.getStatus() == BedStatus.OCCUPIED && bed.studentId() != null
                && !java.util.Objects.equals(bed.studentId(), nextStudentId)) {
            roomUtilities.assertDeparture(roomId,bed.studentId(),true);
            roomUtilities.afterDeparture(roomId,bed.studentId());
        }
        if (status == BedStatus.OCCUPIED) {
            String studentId = request.studentId();
            if (studentId == null || studentId.isBlank()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST, "studentId không được để trống khi giường có người ở");
            }
            if (studentRepository.findById(studentId).isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy sinh viên");
            }
            bed.setStudent(references.student(studentId));
        } else {
            bed.setStudent(null);
        }
        bed.setStatus(status);
        bedRepository.save(bed);
        return toResponse(room);
    }

    private void applyRequest(Room room, RoomRequest request, boolean isCreate) {
        Building building = buildingRepository
                .findById(request.buildingId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa"));
        Floor floor = floorRepository
                .findById(request.floorId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tầng"));
        if (!floor.getBuilding().getId().equals(building.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tầng không thuộc tòa đã chọn");
        }
        room.setCode(request.code().trim());
        room.setBuilding(building);
        room.setFloor(floor);
        room.setType(request.type());
        room.setArea(request.area());
        applyRoomType(room, request, isCreate);
        room.setNotes(request.notes());
        RoomStatus status = parseStatus(request.status());
        if (status != null) {
            room.setStatus(status);
        } else if (isCreate) {
            room.setStatus(RoomStatus.EMPTY);
        }
    }

    /**
     * Loại phòng quyết định giá, sức chứa và cấu hình giường. Phòng cũ chưa được gán loại vẫn sửa được thông tin
     * (giữ giá cũ) cho đến khi chạy backfill; phòng mới bắt buộc chọn loại.
     */
    private void applyRoomType(Room room, RoomRequest request, boolean isCreate) {
        String typeId = request.roomTypeId();
        if (isBlank(typeId) && !isCreate && room.getRoomType() != null) {
            typeId = room.getRoomType().getId();
        }
        if (isBlank(typeId)) {
            if (isCreate) throw badRequest("Vui lòng chọn loại phòng", "ROOM_TYPE_REQUIRED");
            if (request.capacity() != null) room.setCapacity(request.capacity());
            if (request.hasBunkBeds() != null) room.setHasBunkBeds(request.hasBunkBeds());
            return;
        }

        RoomType type = roomTypes.findLocked(typeId)
                .orElseThrow(() -> badRequest("Không tìm thấy loại phòng", "ROOM_TYPE_NOT_FOUND"));
        boolean typeChanged = room.getRoomType() == null || !typeId.equals(room.getRoomType().getId());
        // Phòng đang thuộc loại đã ngừng sử dụng vẫn sửa được; chỉ chặn gán mới vào loại đó.
        if (!type.isActive() && (isCreate || typeChanged)) {
            throw badRequest("Loại phòng đã ngừng sử dụng", "ROOM_TYPE_INACTIVE");
        }
        boolean capacityMismatch = request.capacity() != null && request.capacity() != type.getCapacity();
        boolean bunkMismatch = request.hasBunkBeds() != null && request.hasBunkBeds() != type.isHasBunkBeds();
        if (capacityMismatch || bunkMismatch) {
            throw badRequest("Sức chứa/cấu hình giường phải khớp loại phòng", "ROOM_TYPE_MISMATCH");
        }
        room.setRoomType(type);
        room.setType(type.getName());
        room.setCapacity(type.getCapacity());
        room.setHasBunkBeds(type.isHasBunkBeds());
        room.setPrice(type.getMonthlyPrice());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static ApiException badRequest(String message, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, code, null);
    }

    private void generateBeds(Room room, int capacity) {
        for (int i = 1; i <= capacity; i++) {
            Bed bed = new Bed();
            bed.setCode(String.format("%02d", i));
            bed.setRoom(room);
            bed.setStatus(BedStatus.AVAILABLE);
            room.getBeds().add(bed);
        }
    }

    private void resizeBeds(Room room, int newCapacity) {
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(room.getId());
        int currentCount = beds.size();
        if (newCapacity == currentCount) {
            return;
        }
        if (newCapacity > currentCount) {
            // Mã giường mới lấp vào chỗ trống trong dãy mã để không trùng mã giường còn giữ lại.
            Set<String> existingCodes = beds.stream().map(Bed::getCode).collect(Collectors.toSet());
            int nextCode = 1;
            for (int i = currentCount; i < newCapacity; i++) {
                while (existingCodes.contains(String.format("%02d", nextCode))) nextCode++;
                Bed bed = new Bed();
                bed.setCode(String.format("%02d", nextCode++));
                bed.setRoom(room);
                bed.setStatus(BedStatus.AVAILABLE);
                room.getBeds().add(bed);
                bedRepository.save(bed);
            }
            return;
        }
        int toRemove = currentCount - newCapacity;
        List<Bed> removable = beds.stream()
                .filter(this::isRemovable)
                .sorted(Comparator.comparing(Bed::getCode).reversed())
                .toList();
        if (removable.size() < toRemove) throw capacityInUse();
        List<Bed> removed = removable.subList(0, toRemove);
        Set<String> removedIds = removed.stream().map(Bed::getId).collect(Collectors.toSet());
        room.getBeds().removeIf(bed -> removedIds.contains(bed.getId()));
        bedRepository.deleteAll(removed);
    }

    /** Kiểm tra trước (không ghi) việc giảm sức chứa, dùng cho chế độ chỉ kiểm tra của import phòng. */
    @Transactional(readOnly = true)
    public void validateCapacity(String roomId, int newCapacity) {
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(roomId);
        if (newCapacity >= beds.size()) return;
        long removable = beds.stream().filter(this::isRemovable).count();
        if (removable < beds.size() - newCapacity) throw capacityInUse();
    }

    /** Giường trống/bảo trì, không có sinh viên và chưa từng được bản ghi nghiệp vụ nào tham chiếu. */
    private boolean isRemovable(Bed bed) {
        boolean free = bed.getStatus() == BedStatus.AVAILABLE || bed.getStatus() == BedStatus.MAINTENANCE;
        return free && bed.studentId() == null && !deletionPolicy.hasBedReferences(bed.getId());
    }

    private static ApiException capacityInUse() {
        return new ApiException(HttpStatus.CONFLICT,
                "Không thể giảm sức chứa vì giường còn người ở, giữ chỗ hoặc lịch sử nghiệp vụ",
                "ROOM_CAPACITY_IN_USE", null);
    }

    private RoomResponse toResponse(Room room) {
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(room.getId());
        int occupants = (int) beds.stream().filter(bed -> bed.getStatus() == BedStatus.OCCUPIED).count();
        List<BedResponse> bedResponses = beds.stream()
                .map(bed -> BedResponse.from(bed, resolveStudentName(bed.studentId())))
                .toList();
        return RoomResponse.from(room, occupants, bedResponses);
    }

    private String resolveStudentName(String studentId) {
        if (studentId == null) {
            return null;
        }
        return studentRepository.findById(studentId).map(student -> student.getFullName()).orElse(null);
    }

    private Room findOrThrow(String id) {
        return roomRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
    }

    private Specification<Room> buildSpecification(
            String keyword, String buildingId, String floorId, RoomStatus status) {
        Specification<Room> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and(
                    (root, query, cb) -> cb.like(cb.lower(root.get("code")), pattern));
        }
        if (buildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("building").get("id"), buildingId));
        }
        if (floorId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("floor").get("id"), floorId));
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

    private RoomStatus parseStatus(String status) {
        if (status == null || status.isBlank() || status.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return RoomStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái phòng không hợp lệ");
        }
    }

    private BedStatus parseBedStatus(String status) {
        try {
            return BedStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái giường không hợp lệ");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }

    @Transactional(readOnly = true)
    public List<RoomResidentResponse> residents(String roomId) {
        if (!roomRepository.existsById(roomId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng");
        }
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(roomId).stream()
                .filter(bed -> bed.getStatus() == BedStatus.OCCUPIED && bed.studentId() != null)
                .toList();
        Map<String, Student> students = studentRepository
                .findAllById(beds.stream().map(Bed::studentId).toList()).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity()));
        return beds.stream()
                .filter(bed -> students.containsKey(bed.studentId()))
                .map(bed -> toResponse(bed, students.get(bed.studentId())))
                .toList();
    }

    private RoomResidentResponse toResponse(Bed bed, Student student) {
        return new RoomResidentResponse(
                student.getId(),
                student.getStudentCode(),
                student.getFullName(),
                normalizeGender(student.getGender()),
                student.getPhone(),
                student.getEmail(),
                student.getFaculty(),
                student.getClassName(),
                bed.getCode(),
                student.getStartDate(),
                student.getEndDate());
    }

    private static String normalizeGender(String gender) {
        if (gender == null) {
            return "other";
        }
        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "nam", "male" -> "male";
            case "nữ", "nu", "female" -> "female";
            default -> "other";
        };
    }
}
