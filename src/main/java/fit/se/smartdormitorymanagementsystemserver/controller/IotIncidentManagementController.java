package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentDetailsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.ResolveIncidentRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/iot-incidents")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE')")
public class IotIncidentManagementController {

    private final IotIncidentService iotIncidentService;
    private final CurrentUserService currentUserService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('iot.xem', 'ai.xem'))")
    public ResponseEntity<PageResponse<IotIncidentResponse>> getIncidents(
            @RequestParam(required = false) String roomCode,
            @RequestParam(required = false) IotIncidentStatus status,
            @RequestParam(required = false) IotIncidentSeverity severity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Pageable pageable = incidentPage(page, size);
        return ResponseEntity.ok(iotIncidentService.searchIncidents(roomCode, status, severity, pageable));
    }

    @PostMapping({"/search", "/list"})
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('iot.xem', 'ai.xem'))")
    public ResponseEntity<PageResponse<IotIncidentResponse>> searchIncidentsPost(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roomCode,
            @RequestParam(required = false) IotIncidentStatus status,
            @RequestParam(required = false) IotIncidentSeverity severity) {

        int targetPage = page;
        int targetSize = size;
        String targetRoomCode = roomCode;
        IotIncidentStatus targetStatus = status;
        IotIncidentSeverity targetSeverity = severity;

        try {
            if (body != null) {
                if (body.get("page") != null) targetPage = Integer.parseInt(String.valueOf(body.get("page")));
                if (body.get("size") != null) targetSize = Integer.parseInt(String.valueOf(body.get("size")));
                if (body.get("roomCode") != null) targetRoomCode = String.valueOf(body.get("roomCode"));
                if (body.get("status") != null) {
                    targetStatus = IotIncidentStatus.valueOf(String.valueOf(body.get("status")));
                }
                if (body.get("severity") != null) {
                    targetSeverity = IotIncidentSeverity.valueOf(String.valueOf(body.get("severity")));
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bộ lọc sự cố IoT không hợp lệ");
        }

        Pageable pageable = incidentPage(targetPage, targetSize);
        return ResponseEntity.ok(iotIncidentService.searchIncidents(targetRoomCode, targetStatus, targetSeverity, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('iot.xem', 'ai.xem'))")
    public ResponseEntity<IotIncidentResponse> getIncidentDetail(@PathVariable String id) {
        return ResponseEntity.ok(iotIncidentService.getIncidentById(id));
    }

    @PostMapping("/details")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('iot.xem', 'ai.xem'))")
    public ResponseEntity<IotIncidentResponse> getIncidentDetailPost(
            @Valid @RequestBody IotIncidentDetailsRequest request) {
        return ResponseEntity.ok(iotIncidentService.getIncidentById(request.id()));
    }

    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('iot.quan_ly'))")
    public ResponseEntity<IotIncidentResponse> acknowledgeIncident(@PathVariable String id) {
        User currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(iotIncidentService.acknowledgeIncident(id, currentUser));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('iot.quan_ly'))")
    public ResponseEntity<IotIncidentResponse> resolveIncident(
            @PathVariable String id,
            @Valid @RequestBody ResolveIncidentRequest request) {
        User currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(iotIncidentService.resolveIncident(id, request, currentUser));
    }

    private Pageable incidentPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trang hoặc số dòng sự cố IoT không hợp lệ");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
