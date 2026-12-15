package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotIncidentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityAccountRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy.Deletability;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý phòng và giường: tra cứu, tạo, sửa (đổi sức chứa), xóa, trạng thái giường và người đang ở. */
@Service
public class RoomService {
    /** Cột tính toán của bảng phòng: sĩ số = số giường đang có sinh viên ở (OCCUPIED). */
    private static final ComputedSort<Room> COMPUTED_SORT = new ComputedSort<Room>()
            .with("occupants", (root, query, cb) -> {
                var sub = query.subquery(Long.class);
                var bed = sub.from(Bed.class);
                return sub.select(cb.count(bed)).where(
                        cb.equal(bed.get("room"), root), cb.equal(bed.get("status"), BedStatus.OCCUPIED));
            });

    private final EntityReferenceResolver references;
    private final RoomRepository roomRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final RoomUtilityAccountRepository utilityAccountRepository;
    private final IotDeviceRepository iotDeviceRepository;
    private final IotIncidentRepository iotIncidentRepository;

    @Autowired
    private RoomUtilityService roomUtilities;

    @Autowired
    private RoomDeletionPolicy deletionPolicy;

    @Autowired
    private AuditLogService audit;

    /** Kết quả xóa hàng loạt: phòng đã xóa và phòng bị chặn kèm lý do. */
    public record BatchDeletion(List<String> deleted, List<Deletability> blocked) {}

    /** Tạo dịch vụ phòng. */
    public RoomService(EntityReferenceResolver references,
            RoomRepository roomRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            IotDeviceRepository iotDeviceRepository, IotIncidentRepository iotIncidentRepository,
            RoomUtilityAccountRepository utilityAccountRepository) {
        this.references = references;
        this.utilityAccountRepository = utilityAccountRepository;
        this.roomRepository = roomRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.iotDeviceRepository = iotDeviceRepository;
        this.iotIncidentRepository = iotIncidentRepository;
    }

    /** Danh sách phòng theo bộ lọc, sắp xếp mặc định. */
    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue) {
        return getRooms(page, size, keyword, buildingId, floorId, statusValue, null, null);
    }

    /** Danh sách phòng theo tầng, tòa, trạng thái, từ khóa, có sắp xếp. */
    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue,
            String sortBy, String sortDirection) {
        return getRooms(page, size, keyword, buildingId, floorId, statusValue, sortBy, sortDirection,
                (root, query, cb) -> cb.conjunction());
    }

    /** Phòng sinh viên chuyển tới được: như danh sách phòng, chỉ lấy tầng hợp giới tính (xem {@link TransferGenderPolicy}). */
    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> getRoomsForTransfer(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue,
            String sortBy, String sortDirection, Gender studentGender) {
        return getRooms(page, size, keyword, buildingId, floorId, statusValue, sortBy, sortDirection,
                (root, query, cb) -> TransferGenderPolicy.allowed(cb, root.get("floor"), studentGender));
    }

    private PageResponse<RoomResponse> getRooms(
            int page, int size, String keyword, String buildingId, String floorId, String statusValue,
            String sortBy, String sortDirection, Specification<Room> scope) {
        validatePage(page, size);
        String normalizedKeyword = normalize(keyword);
        String normalizedBuildingId = normalize(buildingId);
        String normalizedFloorId = normalize(floorId);
        RoomStatus status = parseStatus(statusValue);
        Specification<Room> specification = buildSpecification(
                normalizedKeyword, normalizedBuildingId, normalizedFloorId, status).and(scope);
        var plan = COMPUTED_SORT.plan(specification, page, size, sortBy, sortDirection,
                () -> FacilitySort.resolve(sortBy, sortDirection, Map.of(
                        "code", "code", "type", "type", "capacity", "capacity",
                        "price", "price", "status", "status")));
        return PageResponse.from(
                roomRepository.findAll(plan.specification(), plan.pageable()).map(this::toResponse));
    }

    /** Chi tiết phòng kèm giường. */
    @Transactional(readOnly = true)
    public RoomResponse getRoomById(String id) {
        return toResponse(findOrThrow(id));
    }

    /** Tạo phòng và sinh giường theo sức chứa. */
    @Transactional
    public RoomResponse createRoom(RoomRequest request) {
        if (roomRepository.existsByCodeIgnoreCase(request.code().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã phòng đã tồn tại");
        }
        Room room = new Room();
        applyRequest(room, request, true);
        Room saved = roomRepository.save(room);
        generateBeds(saved, request.capacity());
        return toResponse(roomRepository.save(saved));
    }

    /** Cập nhật phòng; đổi sức chứa thì thêm/bớt giường trống. */
    @Transactional
    public RoomResponse updateRoom(String id, RoomRequest request) {
        Room room = findOrThrow(id);
        if (roomRepository.existsByCodeIgnoreCaseAndIdNot(request.code().trim(), id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Mã phòng đã tồn tại");
        }
        applyRequest(room, request, false);
        resizeBeds(room, request.capacity());
        return toResponse(roomRepository.save(room));
    }

    /** Phòng có xóa được không và các dữ liệu đang chặn. */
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

    /** Xóa nhiều phòng (khóa theo thứ tự id); trả các phòng đã xóa và bị chặn. */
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

    /** Đổi trạng thái giường trống/bảo trì (không đụng giường có người). */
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
                && !Objects.equals(bed.studentId(), nextStudentId)) {
            roomUtilities.assertDeparture(roomId,bed.studentId());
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

    /** Gán dữ liệu gửi lên vào phòng (tầng phải tồn tại, mã không trùng). */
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
        boolean followsParent = !isCreate
                && !room.getFloor().getId().equals(floor.getId())
                && FacilityPricing.effectiveRoomSource(room) != PriceSource.ROOM;
        room.setCode(request.code().trim());
        room.setFloor(floor);
        applyPrice(room, floor, request.price(), isCreate, followsParent);
        room.setType(request.type());
        room.setArea(request.area());
        room.setCapacity(request.capacity());
        room.setHasBunkBeds(request.hasBunkBeds());
        room.setNotes(request.notes());
        RoomStatus status = parseStatus(request.status());
        if (status != null) {
            room.setStatus(status);
        } else if (isCreate) {
            room.setStatus(RoomStatus.EMPTY);
        }
    }

    /**
     * Giá phòng. Phòng mới: không nhập hoặc nhập bằng giá tầng → theo tầng; khác → giá riêng. Phòng đã có: số tiền
     * khác giá đang áp dụng → giá riêng (bản cập nhật mới nhất); bằng hoặc không gửi → giữ nguyên, trừ khi phòng
     * chuyển sang tầng khác mà đang theo giá tòa/tầng thì nhận giá của tầng mới.
     */
    private void applyPrice(
            Room room, Floor floor, BigDecimal requested, boolean isCreate, boolean movedWhileInheriting) {
        OffsetDateTime now = FacilityPricing.now();
        BigDecimal reference = isCreate ? FacilityPricing.effectiveFloorPrice(floor) : room.getPrice();
        if (FacilityPricing.changed(reference, requested)) {
            FacilityPricing.setOwnPrice(room, requested, now);
        } else if (isCreate || movedWhileInheriting) {
            FacilityPricing.inheritFloor(room, floor, now);
        }
    }

    /** Sinh giường cho phòng mới. */
    private void generateBeds(Room room, int capacity) {
        for (int i = 1; i <= capacity; i++) {
            Bed bed = new Bed();
            bed.setCode(String.format("%02d", i));
            bed.setRoom(room);
            bed.setStatus(BedStatus.AVAILABLE);
            room.getBeds().add(bed);
        }
    }

    /** Thêm giường hoặc bỏ giường trống chưa có lịch sử khi đổi sức chứa. */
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

    /** Lỗi 409 khi không giảm được sức chứa. */
    private static ApiException capacityInUse() {
        return new ApiException(HttpStatus.CONFLICT,
                "Không thể giảm sức chứa vì giường còn người ở, giữ chỗ hoặc lịch sử nghiệp vụ",
                "ROOM_CAPACITY_IN_USE", null);
    }

    /** Phòng kèm số người ở và danh sách giường. */
    private RoomResponse toResponse(Room room) {
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(room.getId());
        int occupants = (int) beds.stream().filter(bed -> bed.getStatus() == BedStatus.OCCUPIED).count();
        List<BedResponse> bedResponses = beds.stream()
                .map(bed -> BedResponse.from(bed, resolveStudentName(bed.studentId())))
                .toList();
        return RoomResponse.from(room, occupants, bedResponses, effectiveStatus(room, occupants));
    }

    /** Trạng thái hiển thị: bảo trì giữ nguyên, còn lại có người ở là đang sử dụng, không thì trống. */
    static RoomStatus effectiveStatus(Room room, int occupants) {
        if (room.getStatus() == RoomStatus.MAINTENANCE) {
            return RoomStatus.MAINTENANCE;
        }
        return occupants > 0 ? RoomStatus.ACTIVE : RoomStatus.EMPTY;
    }

    /** Tên sinh viên theo id; không có thì null. */
    private String resolveStudentName(String studentId) {
        if (studentId == null) {
            return null;
        }
        return studentRepository.findById(studentId).map(student -> student.getFullName()).orElse(null);
    }

    /** Phòng theo id; không thấy thì 404. */
    private Room findOrThrow(String id) {
        return roomRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
    }

    /** Điều kiện tìm phòng theo tầng, tòa, trạng thái, từ khóa. */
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
                    (root, query, cb) -> cb.equal(root.get("floor").get("building").get("id"), buildingId));
        }
        if (floorId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("floor").get("id"), floorId));
        }
        if (status == RoomStatus.MAINTENANCE) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        } else if (status != null) {
            // Đang sử dụng / trống suy ra từ giường có người ở (giống báo cáo công suất),
            // vì cột status chỉ được đặt tay và không đổi khi sinh viên nhận hoặc trả phòng.
            boolean occupied = status == RoomStatus.ACTIVE;
            specification = specification.and((root, query, cb) -> {
                var sub = query.subquery(String.class);
                var bed = sub.from(Bed.class);
                sub.select(bed.get("id")).where(
                        cb.equal(bed.get("room"), root),
                        cb.equal(bed.get("status"), BedStatus.OCCUPIED));
                return cb.and(
                        cb.notEqual(root.get("status"), RoomStatus.MAINTENANCE),
                        occupied ? cb.exists(sub) : cb.not(cb.exists(sub)));
            });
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

    /** Trạng thái giường từ chuỗi; sai thì 400. */
    private BedStatus parseBedStatus(String status) {
        try {
            return BedStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái giường không hợp lệ");
        }
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }

    /** Sinh viên đang ở phòng theo thứ tự giường. */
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
        String representativeId = utilityAccountRepository.findById(roomId)
                .map(account -> account.representativeId())
                .orElse(null);
        return beds.stream()
                .filter(bed -> students.containsKey(bed.studentId()))
                .map(bed -> toResponse(bed, students.get(bed.studentId()), representativeId))
                .toList();
    }

    /** Thông tin người ở kèm giường; {@code representativeId} là trưởng phòng hiện tại (có thể null). */
    private RoomResidentResponse toResponse(Bed bed, Student student, String representativeId) {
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
                student.getEndDate(),
                student.getId().equals(representativeId));
    }

    /** Giới tính chuẩn hóa: male, female hoặc other. */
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
