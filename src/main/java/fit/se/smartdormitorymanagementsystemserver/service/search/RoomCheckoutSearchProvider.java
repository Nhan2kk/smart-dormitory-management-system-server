package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService;
import org.springframework.stereotype.Component;

/** Tìm yêu cầu trả phòng theo mã yêu cầu, mã hoặc tên sinh viên. */
@Component
public class RoomCheckoutSearchProvider implements GlobalSearchProvider {
    private final RoomCheckoutRequestService service;

    /** Tạo provider dùng service trả phòng. */
    public RoomCheckoutSearchProvider(RoomCheckoutRequestService service) {
        this.service = service;
    }

    @Override
    public String type() {
        return "roomCheckouts";
    }

    @Override
    public String permission() {
        return PermissionCodes.ROOM_CHECKOUT_READ;
    }

    @Override
    public int order() {
        return 50;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = service.search(0, limit, keyword, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(RoomCheckoutRequestResponse request) {
        return new GlobalSearchItem(
                request.id(),
                request.studentName(),
                SearchText.join(request.studentCode(), request.building(), request.room()),
                request.status(),
                null);
    }
}
