package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.IotDeviceService;
import org.springframework.stereotype.Component;

/** Tìm thiết bị IoT theo mã thiết bị, tên, phòng. */
@Component
public class IotDeviceSearchProvider implements GlobalSearchProvider {
    private final IotDeviceService service;

    /** Tạo provider dùng service thiết bị IoT. */
    public IotDeviceSearchProvider(IotDeviceService service) {
        this.service = service;
    }

    @Override
    public String type() {
        return "iotDevices";
    }

    @Override
    public String permission() {
        return PermissionCodes.IOT_READ;
    }

    @Override
    public int order() {
        return 70;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = service.getDevices(0, limit, keyword, null, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(IotDeviceResponse device) {
        return new GlobalSearchItem(
                device.getId(),
                device.getName(),
                SearchText.join(device.getDeviceId(), device.getRoomCode()),
                device.getStatus() == null ? null : device.getStatus().name(),
                null);
    }
}
