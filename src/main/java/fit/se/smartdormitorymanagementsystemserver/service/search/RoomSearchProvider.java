package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import org.springframework.stereotype.Component;

/** Tìm phòng theo mã phòng/tòa; dòng phụ là tòa, tầng và số người đang ở. */
@Component
public class RoomSearchProvider implements GlobalSearchProvider {
    private final RoomService roomService;

    /** Tạo provider dùng service phòng. */
    public RoomSearchProvider(RoomService roomService) {
        this.roomService = roomService;
    }

    @Override
    public String type() {
        return "rooms";
    }

    @Override
    public String permission() {
        return PermissionCodes.ROOM_READ;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = roomService.getRooms(0, limit, keyword, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(RoomResponse room) {
        return new GlobalSearchItem(
                room.id(),
                room.code(),
                SearchText.join(room.buildingName(), room.floorName(), room.occupants() + "/" + room.capacity()),
                room.status(),
                null);
    }
}
