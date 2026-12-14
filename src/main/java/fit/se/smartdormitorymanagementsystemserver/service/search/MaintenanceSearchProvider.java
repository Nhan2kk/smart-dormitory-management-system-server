package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import org.springframework.stereotype.Component;

/** Tìm yêu cầu hỗ trợ & bảo trì theo mã, tiêu đề, sinh viên. */
@Component
public class MaintenanceSearchProvider implements GlobalSearchProvider {
    private final SupportMaintenanceRequestService service;

    /** Tạo provider dùng service hỗ trợ & bảo trì. */
    public MaintenanceSearchProvider(SupportMaintenanceRequestService service) {
        this.service = service;
    }

    @Override
    public String type() {
        return "maintenance";
    }

    @Override
    public String permission() {
        return PermissionCodes.MAINTENANCE_READ;
    }

    @Override
    public int order() {
        return 60;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = service.search(0, limit, keyword, null, null, null, null, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(SupportMaintenanceRequestResponse request) {
        return new GlobalSearchItem(
                request.id(),
                request.title(),
                SearchText.join(request.studentCode(), request.studentName(), request.room()),
                request.status(),
                null);
    }
}
