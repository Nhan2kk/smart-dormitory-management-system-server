package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.History;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Preview;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.PriceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Response;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomPriceChangeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTypeStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomPriceChange;
import fit.se.smartdormitorymanagementsystemserver.models.RoomType;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomPriceChangeRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTypeRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loại phòng và bảng giá. Loại phòng là nguồn giá duy nhất: đổi giá một loại đồng bộ giá của mọi phòng thuộc
 * loại đó trong cùng transaction, có lịch sử và ngày hiệu lực. Giá đã chốt ở đăng ký/cư trú không bị sửa.
 */
@Service
@Transactional
public class RoomTypeService {
    public static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    /** Yêu cầu chuyển phòng chưa kết thúc: chờ xử lý hoặc đã duyệt nhưng chờ tất toán. */
    private static final List<RoomTransferStatus> OPEN_TRANSFER_STATUSES;

    static {
        List<RoomTransferStatus> statuses = new ArrayList<>(RoomTransferStatus.AWAITING_PROCESSING);
        statuses.add(RoomTransferStatus.AWAITING_SETTLEMENT);
        OPEN_TRANSFER_STATUSES = List.copyOf(statuses);
    }

    private final RoomTypeRepository types;
    private final RoomPriceChangeRepository changes;
    private final RoomRepository rooms;
    private final EntityManager entityManager;
    private final CurrentUserService currentUser;
    private final AuditLogService audit;
    private final BusinessNotifier notifier;

    public RoomTypeService(
            RoomTypeRepository types,
            RoomPriceChangeRepository changes,
            RoomRepository rooms,
            EntityManager entityManager,
            CurrentUserService currentUser,
            AuditLogService audit,
            BusinessNotifier notifier) {
        this.types = types;
        this.changes = changes;
        this.rooms = rooms;
        this.entityManager = entityManager;
        this.currentUser = currentUser;
        this.audit = audit;
        this.notifier = notifier;
    }

    // ---------------------------------------------------------------- Loại phòng

    /** Sinh viên chỉ thấy loại đang sử dụng; quản lý lọc theo trạng thái/từ khóa. */
    @Transactional(readOnly = true)
    public PageResponse<Response> search(Search request, boolean student) {
        Specification<RoomType> specification = (root, query, cb) -> cb.conjunction();
        RoomTypeStatus status = student ? RoomTypeStatus.ACTIVE : parseStatus(request.status());
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (request.keyword() != null && !request.keyword().isBlank()) {
            String pattern = "%" + request.keyword().trim().toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("code")), pattern),
                    cb.like(cb.lower(root.get("name")), pattern)));
        }
        var page = PageRequest.of(request.page(), request.size(), Sort.by("code"));
        return PageResponse.from(types.findAll(specification, page).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public Response detail(String id) {
        return toResponse(find(id));
    }

    public Response create(Request request) {
        if (types.existsByCodeIgnoreCase(request.code().trim())) {
            throw conflict("Mã loại phòng đã tồn tại", "ROOM_TYPE_CODE_EXISTS");
        }
        RoomType type = new RoomType();
        apply(type, request);
        type.setMonthlyPrice(request.monthlyPrice());
        types.saveAndFlush(type);
        auditType("ROOM_TYPE_CREATED", type);
        return toResponse(type);
    }

    public Response update(String id, Request request) {
        RoomType type = locked(id);
        if (types.existsByCodeIgnoreCaseAndIdNot(request.code().trim(), id)) {
            throw conflict("Mã loại phòng đã tồn tại", "ROOM_TYPE_CODE_EXISTS");
        }
        boolean bedLayoutChanged =
                type.getCapacity() != request.capacity() || type.isHasBunkBeds() != request.hasBunkBeds();
        if (bedLayoutChanged && rooms.countByRoomType_Id(id) > 0) {
            throw conflict("Loại đã có phòng; không thể đổi sức chứa hoặc cấu hình giường", "ROOM_TYPE_IN_USE");
        }
        // Đổi giá phải đi qua luồng điều chỉnh giá để có lịch sử và ngày hiệu lực.
        if (type.getMonthlyPrice().compareTo(request.monthlyPrice()) != 0) {
            throw badRequest(
                    "Vui lòng dùng chức năng điều chỉnh giá để lưu lịch sử và ngày hiệu lực", "USE_PRICE_CHANGE");
        }
        apply(type, request);
        types.saveAndFlush(type);
        rooms.syncTypeName(id, type.getName());
        auditType("ROOM_TYPE_UPDATED", type);
        return toResponse(type);
    }

    public void delete(String id) {
        RoomType type = locked(id);
        if (rooms.countByRoomType_Id(id) > 0 || changes.existsByRoomType_Id(id)) {
            throw conflict("Loại phòng đã có phòng hoặc lịch sử giá; hãy ngừng sử dụng loại", "ROOM_TYPE_IN_USE");
        }
        types.delete(type);
        auditType("ROOM_TYPE_DELETED", type);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> statistics() {
        Object[] prices = entityManager
                .createQuery("select count(t), min(t.monthlyPrice), max(t.monthlyPrice) from RoomType t", Object[].class)
                .getSingleResult();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", prices[0]);
        result.put("minPrice", prices[1]);
        result.put("maxPrice", prices[2]);
        result.put("pending", changes.countByStatus(RoomPriceChangeStatus.SCHEDULED));
        return result;
    }

    public RoomType find(String id) {
        return types.findById(id).orElseThrow(RoomTypeService::notFound);
    }

    // ---------------------------------------------------------------- Điều chỉnh giá

    /** Tác động dự kiến của một lần đổi giá, hiển thị trước khi người dùng xác nhận. */
    @Transactional(readOnly = true)
    public Preview preview(PriceRequest request) {
        RoomType type = find(request.roomTypeId());
        long occupiedRooms = entityManager.createQuery(
                        "select count(distinct b.room.id) from Bed b "
                                + "where b.room.roomType.id = :id and b.status = :status",
                        Long.class)
                .setParameter("id", type.getId())
                .setParameter("status", BedStatus.OCCUPIED)
                .getSingleResult();
        long pendingRegistrations = entityManager.createQuery(
                        "select count(r) from Registration r where r.room.roomType.id = :id and r.status = :status",
                        Long.class)
                .setParameter("id", type.getId())
                .setParameter("status", RegistrationStatus.PENDING_PAYMENT)
                .getSingleResult();
        long openTransfers = entityManager.createQuery(
                        "select count(r) from RoomTransferRequest r "
                                + "where (r.desiredRoom.roomType.id = :id or r.currentRoom.roomType.id = :id) "
                                + "and r.status in :statuses",
                        Long.class)
                .setParameter("id", type.getId())
                .setParameter("statuses", OPEN_TRANSFER_STATUSES)
                .getSingleResult();
        return new Preview(
                rooms.countByRoomType_Id(type.getId()),
                occupiedRooms,
                pendingRegistrations,
                openTransfers,
                type.getMonthlyPrice(),
                request.newPrice());
    }

    /** Ngày hiệu lực hôm nay/quá khứ: áp ngay. Ngày tương lai: lưu lịch cho scheduler. */
    public History changePrice(PriceRequest request) {
        RoomType type = locked(request.roomTypeId());
        LocalDate today = LocalDate.now(VN);
        boolean immediate = !request.effectiveFrom().isAfter(today);
        if (immediate) {
            // Áp trước các lịch đã đến hạn của loại này để lịch sử giá đúng thứ tự.
            changes.findByRoomType_IdAndStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromAscCreatedAtAsc(
                            type.getId(), RoomPriceChangeStatus.SCHEDULED, today)
                    .forEach(due -> {
                        applyPrice(due);
                        auditChange(due, "ROOM_PRICE_APPLIED");
                    });
        }

        RoomPriceChange change = new RoomPriceChange();
        change.setRoomType(type);
        change.setOldPrice(type.getMonthlyPrice());
        change.setNewPrice(request.newPrice());
        change.setEffectiveFrom(request.effectiveFrom());
        change.setReason(request.reason().trim());
        change.setChangedBy(currentUser.getCurrentUser().getUsername());
        changes.saveAndFlush(change);
        if (immediate) applyPrice(change);
        auditChange(change, "ROOM_PRICE_CHANGED");
        return toHistory(change);
    }

    public History cancel(String id) {
        RoomPriceChange change = lockedChange(id);
        if (change.getStatus() != RoomPriceChangeStatus.SCHEDULED) {
            throw conflict("Chỉ hủy được thay đổi giá đang chờ áp dụng", "PRICE_CHANGE_NOT_PENDING");
        }
        change.setStatus(RoomPriceChangeStatus.CANCELLED);
        auditChange(change, "ROOM_PRICE_CANCELLED");
        return toHistory(change);
    }

    /**
     * Gọi qua Spring proxy từ {@link RoomPriceScheduler}: mỗi lịch commit độc lập. Khóa loại phòng rồi khóa
     * lịch nên hai scheduler chạy song song chỉ áp một lần.
     */
    public void applyScheduled(String id) {
        if (!changes.existsById(id)) return;
        RoomPriceChange change = lockedChange(id);
        boolean due = change.getStatus() == RoomPriceChangeStatus.SCHEDULED
                && !change.getEffectiveFrom().isAfter(LocalDate.now(VN));
        if (!due) return;

        long newerApplied = changes.countNewerApplied(
                change.getRoomType().getId(),
                change.getEffectiveFrom(),
                change.getCreatedAt(),
                RoomPriceChangeStatus.APPLIED);
        if (newerApplied > 0) {
            // Lịch cũ không được ghi đè mức giá mới hơn đã áp dụng.
            change.setStatus(RoomPriceChangeStatus.CANCELLED);
            change.setReason(Objects.toString(change.getReason(), "")
                    + " (Bỏ qua lịch cũ vì đã có giá mới hơn được áp dụng)");
            changes.save(change);
            auditChange(change, "ROOM_PRICE_CANCELLED");
            return;
        }
        applyPrice(change);
        auditChange(change, "ROOM_PRICE_APPLIED");
    }

    @Transactional(readOnly = true)
    public PageResponse<History> history(Search request) {
        var page = PageRequest.of(request.page(), request.size(), Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(changes.findAll(page).map(this::toHistory));
    }

    private void applyPrice(RoomPriceChange change) {
        RoomType type = change.getRoomType();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        change.setOldPrice(type.getMonthlyPrice());
        type.setMonthlyPrice(change.getNewPrice());
        types.saveAndFlush(type);
        change.setAffectedRooms(rooms.syncPriceByType(type.getId(), change.getNewPrice(), now));
        change.setStatus(RoomPriceChangeStatus.APPLIED);
        change.setAppliedAt(now);
        changes.save(change);
        notifier.staff(
                "ROOM_PRICE",
                change.getId(),
                "APPLIED",
                "Điều chỉnh giá phòng",
                type.getName() + ": " + change.getNewPrice().toPlainString() + " đồng/tháng, áp dụng "
                        + change.getAffectedRooms() + " phòng",
                NotifyKind.INFO,
                NotificationPriority.NORMAL,
                "/facilities/room-types");
    }

    // ---------------------------------------------------------------- Hỗ trợ

    private void apply(RoomType type, Request request) {
        type.setCode(request.code().trim().toUpperCase(Locale.ROOT));
        type.setName(request.name().trim());
        type.setCapacity(request.capacity());
        type.setHasBunkBeds(request.hasBunkBeds());
        type.setDescription(request.description());
        RoomTypeStatus status = parseStatus(request.status());
        if (status != null) type.setStatus(status);
    }

    private RoomType locked(String id) {
        return types.findLocked(id).orElseThrow(RoomTypeService::notFound);
    }

    /** Khóa theo thứ tự loại phòng → lịch giá (giống luồng đổi giá) để tránh deadlock. */
    private RoomPriceChange lockedChange(String id) {
        RoomPriceChange initial = changes.findById(id).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "Không tìm thấy thay đổi giá", "PRICE_CHANGE_NOT_FOUND", null));
        locked(initial.getRoomType().getId());
        RoomPriceChange change = changes.findLocked(id).orElseThrow();
        entityManager.refresh(change);
        return change;
    }

    private Response toResponse(RoomType type) {
        long occupiedBeds = entityManager.createQuery(
                        "select count(b) from Bed b where b.room.roomType.id = :id and b.status = :status", Long.class)
                .setParameter("id", type.getId())
                .setParameter("status", BedStatus.OCCUPIED)
                .getSingleResult();
        return new Response(
                type.getId(),
                type.getCode(),
                type.getName(),
                type.getCapacity(),
                type.isHasBunkBeds(),
                type.getMonthlyPrice(),
                type.getDescription(),
                type.getStatus().name(),
                rooms.countByRoomType_Id(type.getId()),
                occupiedBeds);
    }

    private History toHistory(RoomPriceChange change) {
        return new History(
                change.getId(),
                change.getRoomType().getId(),
                change.getRoomType().getName(),
                change.getOldPrice(),
                change.getNewPrice(),
                change.getEffectiveFrom(),
                change.getStatus().name(),
                change.getReason(),
                change.getAffectedRooms(),
                change.getChangedBy(),
                change.getCreatedAt(),
                change.getAppliedAt());
    }

    private void auditChange(RoomPriceChange change, String action) {
        audit.recordSuccessAfterCommit(
                "FACILITY", action, "Cập nhật bảng giá phòng", "ROOM_TYPE",
                change.getRoomType().getId(), change.getRoomType().getName(),
                null, toHistory(change), null, Map.of());
    }

    private void auditType(String action, RoomType type) {
        Map<String, Object> snapshot = Map.of(
                "code", type.getCode(),
                "capacity", type.getCapacity(),
                "monthlyPrice", type.getMonthlyPrice(),
                "status", type.getStatus().name());
        audit.recordSuccessAfterCommit(
                "FACILITY", action, "Quản lý loại phòng", "ROOM_TYPE", type.getId(), type.getName(),
                null, snapshot, currentUser.getCurrentUser(), Map.of());
    }

    private static RoomTypeStatus parseStatus(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return RoomTypeStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw badRequest("Trạng thái loại phòng không hợp lệ", "INVALID_ROOM_TYPE_STATUS");
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy loại phòng", "ROOM_TYPE_NOT_FOUND", null);
    }

    private static ApiException conflict(String message, String code) {
        return new ApiException(HttpStatus.CONFLICT, message, code, null);
    }

    private static ApiException badRequest(String message, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, code, null);
    }
}
