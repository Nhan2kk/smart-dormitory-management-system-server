package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotRoomSnapshotResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.IotRoomSnapshotService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/iot/rooms")
public class InternalIotRoomSnapshotController {
    private final IotRoomSnapshotService service;
    private final String serviceToken;

    public InternalIotRoomSnapshotController(IotRoomSnapshotService service,
            @Value("${app.iot.service-token:}") String serviceToken) {
        this.service = service;
        this.serviceToken = serviceToken;
    }

    @PostMapping("/snapshot")
    public IotRoomSnapshotResponse snapshot(
            @RequestHeader(value = "X-Service-Token", required = false) String incomingToken) {
        if (serviceToken == null || serviceToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình IOT_SERVICE_TOKEN cho kênh nội bộ");
        }
        if (incomingToken == null || !MessageDigest.isEqual(
                serviceToken.getBytes(StandardCharsets.UTF_8),
                incomingToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "X-Service-Token không hợp lệ hoặc bị thiếu");
        }
        return service.snapshot();
    }
}
