package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Phòng: loại, sức chứa, giường tầng và giá lấy từ chính dòng nhập; RoomService tự sinh/giảm giường an toàn. */
class RoomRowImporter extends RowImporter {
    private static final Set<String> YES = Set.of("x", "1", "true", "yes", "có", "co");
    private static final Set<String> NO = Set.of("0", "false", "no", "không", "khong");

    private final RoomRepository rooms;
    private final RoomService roomService;
    private final EnumLabelResolver labels;

    /** Bộ nhập dòng phòng. */
    RoomRowImporter(Validator validator, RoomRepository rooms, RoomService roomService, EnumLabelResolver labels) {
        super(validator);
        this.rooms = rooms;
        this.roomService = roomService;
        this.labels = labels;
    }

    /** Loại dữ liệu: phòng. */
    @Override
    ImportKind kind() {
        return ImportKind.ROOMS;
    }

    /** Nhập một dòng phòng: tạo mới hoặc cập nhật theo mã; trả true nếu là tạo mới. */
    @Override
    boolean importRow(ImportRow row, Context context) {
        String code = row.required("code");
        Optional<Room> existing = rooms.findByCodeIgnoreCase(code);
        context.assertMode(existing.isPresent());
        FacilityLocationIndex.Location location =
                context.locations().resolve(row.required("building"), row.required("floor"), null, true);
        int capacity = capacity(row);

        String status = labels.resolve(
                row.text("status"),
                existing.map(room -> room.getStatus().name()).orElse("EMPTY"),
                "ACTIVE", "EMPTY", "MAINTENANCE");
        RoomRequest request = new RoomRequest(
                code,
                location.buildingId(),
                location.floorId(),
                row.optional("type"),
                row.decimal("area"),
                capacity,
                bunkBeds(row),
                status,
                row.decimal("price"),
                row.text("notes"));
        validate(request);
        ImportRow.maxLength(code, 30, "Mã phòng");
        // Kiểm tra cả ở chế độ chỉ kiểm tra: giảm sức chứa không được bỏ giường đang có người.
        existing.ifPresent(room -> roomService.validateCapacity(room.getId(), capacity));

        if (!context.dryRun()) {
            if (existing.isPresent()) {
                roomService.updateRoom(existing.get().getId(), request);
            } else {
                roomService.createRoom(request);
            }
        }
        return existing.isPresent();
    }

    /** Sức chứa phòng (số nguyên dương). */
    private static int capacity(ImportRow row) {
        row.required("capacity");
        BigDecimal value = row.decimal("capacity");
        if (value.stripTrailingZeros().scale() > 0 || value.compareTo(BigDecimal.ONE) < 0
                || value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ImportRow.invalid("Sức chứa phải là số nguyên từ 1 đến 100", "INVALID_CAPACITY", "capacity");
        }
        return value.intValue();
    }

    /** Phòng có giường tầng (Có/Không). */
    private static boolean bunkBeds(ImportRow row) {
        String value = row.text("hasBunkBeds");
        if (value.isEmpty()) return false;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (YES.contains(normalized)) return true;
        if (NO.contains(normalized)) return false;
        throw ImportRow.invalid("Giường tầng chỉ nhận Có/Không", "INVALID_BUNK_BEDS", "hasBunkBeds");
    }
}
