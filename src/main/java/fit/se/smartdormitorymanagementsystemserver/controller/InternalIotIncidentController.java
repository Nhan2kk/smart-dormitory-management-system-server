package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentIngestRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Kênh nội bộ để IoT Service gửi sự cố (xác thực bằng service token). */
@Slf4j
@RestController
@RequestMapping("/internal/iot/incidents")
@RequiredArgsConstructor
public class InternalIotIncidentController {

    private final IotIncidentService iotIncidentService;

    @Value("${app.iot.service-token:}")
    private String serviceToken;

    /** Nhận một sự cố từ IoT Service, tạo/gộp sự cố và thông báo cho BQL; sai token trả 401. */
    @PostMapping
    public ResponseEntity<IotIncidentResponse> ingestIncident(
            @RequestHeader(value = "X-Service-Token", required = false) String incomingToken,
            @Valid @RequestBody IotIncidentIngestRequest request) {

        if (serviceToken == null || serviceToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Chưa cấu hình IOT_SERVICE_TOKEN cho kênh nội bộ");
        }
        if (incomingToken == null || !serviceToken.equals(incomingToken)) {
            log.warn("Unauthorized internal IoT incident ingest request with invalid X-Service-Token");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "X-Service-Token không hợp lệ hoặc bị thiếu");
        }

        IotIncidentResponse response = iotIncidentService.ingestIncident(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
