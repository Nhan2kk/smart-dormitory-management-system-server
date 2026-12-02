package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.IotDeviceService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý thiết bị IoT (ESP32) gắn với phòng. */
@RestController
@RequestMapping("/management/iot-devices")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.xem')")
public class IotDeviceController {
    private final IotDeviceService iotDeviceService;

    /** Tạo controller dùng service thiết bị IoT. */
    public IotDeviceController(IotDeviceService iotDeviceService) {
        this.iotDeviceService = iotDeviceService;
    }

    /** Danh sách thiết bị theo từ khóa, tòa, trạng thái; nhận bộ lọc từ body hoặc tham số, phân trang. */
    @ReadRateLimit(key = "iotDevice.getDevices")
    @PostMapping({"", "/list", "/search"})
    public ResponseEntity<PageResponse<IotDeviceResponse>> getDevices(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDirection) {

        int targetPage = page;
        int targetSize = size;
        String targetKeyword = keyword;
        String targetBuildingCode = buildingCode;
        String targetStatus = status;
        String targetSortBy = sortBy;
        String targetSortDirection = sortDirection;

        if (body != null) {
            if (body.get("page") != null) targetPage = Integer.parseInt(String.valueOf(body.get("page")));
            if (body.get("size") != null) targetSize = Integer.parseInt(String.valueOf(body.get("size")));
            if (body.get("keyword") != null) targetKeyword = String.valueOf(body.get("keyword"));
            if (body.get("buildingCode") != null) targetBuildingCode = String.valueOf(body.get("buildingCode"));
            if (body.get("status") != null) targetStatus = String.valueOf(body.get("status"));
            if (body.get("sortBy") != null) targetSortBy = String.valueOf(body.get("sortBy"));
            if (body.get("sortDirection") != null) targetSortDirection = String.valueOf(body.get("sortDirection"));
        }

        return ResponseEntity.ok(iotDeviceService.getDevices(
                targetPage, targetSize, targetKeyword, targetBuildingCode, targetStatus, targetSortBy,
                targetSortDirection));
    }

    /** Thống kê số thiết bị theo trạng thái (online, offline, cảnh báo). */
    @PostMapping({"/summary", "/stats"})
    public ResponseEntity<IotDeviceSummaryResponse> getSummary() {
        return ResponseEntity.ok(iotDeviceService.getSummary());
    }

    /** Chi tiết một thiết bị theo id trên đường dẫn hoặc trong body. */
    @PostMapping({"/{id}/detail", "/{id}", "/detail"})
    public ResponseEntity<IotDeviceResponse> getDeviceById(
            @PathVariable(required = false) String id,
            @RequestBody(required = false) Map<String, Object> body) {
        String targetId = id != null ? id : (body != null && body.get("id") != null ? String.valueOf(body.get("id")) : null);
        return ResponseEntity.ok(iotDeviceService.getDeviceById(targetId));
    }

    /** Đăng ký thiết bị mới và gán phòng. */
    @PostMapping({"/create", "/new"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<IotDeviceResponse> createDevice(@Valid @RequestBody IotDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(iotDeviceService.createDevice(request));
    }

    /** Cập nhật thông tin hoặc phòng gán của thiết bị. */
    @PostMapping({"/{id}/update", "/update/{id}"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<IotDeviceResponse> updateDevice(
            @PathVariable String id, @Valid @RequestBody IotDeviceRequest request) {
        return ResponseEntity.ok(iotDeviceService.updateDevice(id, request));
    }

    /** Xóa thiết bị. */
    @PostMapping({"/{id}/delete", "/delete/{id}"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<Map<String, Object>> deleteDevice(@PathVariable String id) {
        iotDeviceService.deleteDevice(id);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Đã xóa thiết bị thành công.", "id", id));
    }

    /** Đánh dấu thiết bị vừa liên lạc (cập nhật lần ping gần nhất). */
    @PostMapping({"/{deviceId}/ping", "/ping/{deviceId}"})
    public ResponseEntity<IotDeviceResponse> pingDevice(@PathVariable String deviceId) {
        return ResponseEntity.ok(iotDeviceService.pingDevice(deviceId));
    }
}
