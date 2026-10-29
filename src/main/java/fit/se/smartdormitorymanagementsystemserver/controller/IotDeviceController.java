package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.service.IotDeviceService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/iot-devices")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.xem')")
public class IotDeviceController {
    private final IotDeviceService iotDeviceService;

    public IotDeviceController(IotDeviceService iotDeviceService) {
        this.iotDeviceService = iotDeviceService;
    }

    @ReadRateLimit(key = "iotDevice.getDevices")
    @PostMapping({"", "/list", "/search"})
    public ResponseEntity<PageResponse<IotDeviceResponse>> getDevices(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingCode,
            @RequestParam(required = false) String status) {

        int targetPage = page;
        int targetSize = size;
        String targetKeyword = keyword;
        String targetBuildingCode = buildingCode;
        String targetStatus = status;

        if (body != null) {
            if (body.get("page") != null) targetPage = Integer.parseInt(String.valueOf(body.get("page")));
            if (body.get("size") != null) targetSize = Integer.parseInt(String.valueOf(body.get("size")));
            if (body.get("keyword") != null) targetKeyword = String.valueOf(body.get("keyword"));
            if (body.get("buildingCode") != null) targetBuildingCode = String.valueOf(body.get("buildingCode"));
            if (body.get("status") != null) targetStatus = String.valueOf(body.get("status"));
        }

        return ResponseEntity.ok(iotDeviceService.getDevices(targetPage, targetSize, targetKeyword, targetBuildingCode, targetStatus));
    }

    @PostMapping({"/summary", "/stats"})
    public ResponseEntity<IotDeviceSummaryResponse> getSummary() {
        return ResponseEntity.ok(iotDeviceService.getSummary());
    }

    @PostMapping({"/{id}/detail", "/{id}", "/detail"})
    public ResponseEntity<IotDeviceResponse> getDeviceById(
            @PathVariable(required = false) String id,
            @RequestBody(required = false) Map<String, Object> body) {
        String targetId = id != null ? id : (body != null && body.get("id") != null ? String.valueOf(body.get("id")) : null);
        return ResponseEntity.ok(iotDeviceService.getDeviceById(targetId));
    }

    @PostMapping({"/create", "/new"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<IotDeviceResponse> createDevice(@Valid @RequestBody IotDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(iotDeviceService.createDevice(request));
    }

    @PostMapping({"/{id}/update", "/update/{id}"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<IotDeviceResponse> updateDevice(
            @PathVariable String id, @Valid @RequestBody IotDeviceRequest request) {
        return ResponseEntity.ok(iotDeviceService.updateDevice(id, request));
    }

    @PostMapping({"/{id}/delete", "/delete/{id}"})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<Map<String, Object>> deleteDevice(@PathVariable String id) {
        iotDeviceService.deleteDevice(id);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Đã xóa thiết bị thành công.", "id", id));
    }

    @PostMapping({"/{deviceId}/ping", "/ping/{deviceId}"})
    public ResponseEntity<IotDeviceResponse> pingDevice(@PathVariable String deviceId) {
        return ResponseEntity.ok(iotDeviceService.pingDevice(deviceId));
    }
}
