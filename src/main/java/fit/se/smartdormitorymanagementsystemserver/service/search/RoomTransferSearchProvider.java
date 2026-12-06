package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferLocationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import org.springframework.stereotype.Component;

/** Tìm yêu cầu chuyển phòng theo mã yêu cầu, mã hoặc tên sinh viên. */
@Component
public class RoomTransferSearchProvider implements GlobalSearchProvider {
    private final RoomTransferRequestService service;

    /** Tạo provider dùng service chuyển phòng. */
    public RoomTransferSearchProvider(RoomTransferRequestService service) {
        this.service = service;
    }

    @Override
    public String type() {
        return "roomTransfers";
    }

    @Override
    public String permission() {
        return PermissionCodes.ROOM_TRANSFER_READ;
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = service.search(0, limit, keyword, null, null, null, null, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(RoomTransferRequestResponse request) {
        String route = room(request.currentLocation()) + " → " + room(request.desiredLocation());
        return new GlobalSearchItem(
                request.id(),
                request.studentName(),
                SearchText.join(request.studentCode(), route),
                request.status(),
                null);
    }

    private static String room(RoomTransferLocationResponse location) {
        return location == null || location.room() == null ? "—" : location.room();
    }
}
