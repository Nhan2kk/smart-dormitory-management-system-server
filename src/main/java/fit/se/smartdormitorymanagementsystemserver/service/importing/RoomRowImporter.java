package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomType;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTypeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import jakarta.validation.Validator;
import java.util.Optional;

/** Phòng: giá, sức chứa và giường tầng lấy từ mã loại phòng; RoomService tự sinh/giảm giường an toàn. */
class RoomRowImporter extends RowImporter {
    private final RoomRepository rooms;
    private final RoomTypeRepository roomTypes;
    private final RoomService roomService;
    private final EnumLabelResolver labels;

    RoomRowImporter(
            Validator validator,
            RoomRepository rooms,
            RoomTypeRepository roomTypes,
            RoomService roomService,
            EnumLabelResolver labels) {
        super(validator);
        this.rooms = rooms;
        this.roomTypes = roomTypes;
        this.roomService = roomService;
        this.labels = labels;
    }

    @Override
    ImportKind kind() {
        return ImportKind.ROOMS;
    }

    @Override
    boolean importRow(ImportRow row, Context context) {
        String code = row.required("code");
        Optional<Room> existing = rooms.findByCodeIgnoreCase(code);
        context.assertMode(existing.isPresent());
        FacilityLocationIndex.Location location =
                context.locations().resolve(row.required("building"), row.required("floor"), null, true);
        RoomType type = roomTypes.findByCodeIgnoreCase(row.required("roomType"))
                .orElseThrow(() -> ImportRow.invalid("Không tìm thấy mã loại phòng", "ROOM_TYPE_NOT_FOUND"));
        if (!type.isActive()) throw ImportRow.invalid("Loại phòng đã ngừng sử dụng", "ROOM_TYPE_INACTIVE");

        String status = labels.resolve(
                row.text("status"),
                existing.map(room -> room.getStatus().name()).orElse("EMPTY"),
                "ACTIVE", "EMPTY", "MAINTENANCE");
        RoomRequest request = new RoomRequest(
                code,
                location.buildingId(),
                location.floorId(),
                type.getName(),
                row.decimal("area"),
                type.getCapacity(),
                type.isHasBunkBeds(),
                status,
                null,
                row.text("notes"),
                type.getId());
        validate(request);
        ImportRow.maxLength(code, 30, "Mã phòng");
        // Kiểm tra cả ở chế độ chỉ kiểm tra: đổi loại có thể làm giảm sức chứa của phòng đang có người.
        existing.ifPresent(room -> roomService.validateCapacity(room.getId(), type.getCapacity()));

        if (!context.dryRun()) {
            if (existing.isPresent()) {
                roomService.updateRoom(existing.get().getId(), request);
            } else {
                roomService.createRoom(request);
            }
        }
        return existing.isPresent();
    }
}
