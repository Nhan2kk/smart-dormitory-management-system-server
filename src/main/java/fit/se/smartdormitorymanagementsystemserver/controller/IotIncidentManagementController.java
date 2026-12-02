package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentDetailsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.ResolveIncidentRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import fit.se.smartdormitorymanagementsystemserver.service.ListSort;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API xử lý sự cố IoT (quá tải, rò rỉ...) cho ban quản lý. */
@RestController
@RequestMapping("/management/iot-incidents")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE')")
public class IotIncidentManagementController {

    private final IotIncidentService iotIncidentService;
    private final CurrentUserService currentUserService;

    /** Tìm sự cố theo phòng, trạng thái, mức độ; nhận bộ lọc từ body hoặc tham số, phân trang. */
    @ReadRateLimit(key = "iotIncidentManagement.searchIncidentsPost")
    @PostMapping({"/search", "/list"})
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('ai.xem'))")
    public ResponseEntity<PageResponse<IotIncidentResponse>> searchIncidentsPost(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roomCode,
            @RequestParam(required = false) IotIncidentStatus status,
            @RequestParam(required = false) IotIncidentSeverity severity,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDirection) {

        int targetPage = page;
        int targetSize = size;
        String targetRoomCode = roomCode;
        IotIncidentStatus targetStatus = status;
        IotIncidentSeverity targetSeverity = severity;
        String targetSortBy = sortBy;
        String targetSortDirection = sortDirection;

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
                if (body.get("sortBy") != null) targetSortBy = String.valueOf(body.get("sortBy"));
                if (body.get("sortDirection") != null) targetSortDirection = String.valueOf(body.get("sortDirection"));
            }
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bộ lọc sự cố IoT không hợp lệ");
        }

        Pageable pageable = incidentPage(targetPage, targetSize, targetSortBy, targetSortDirection);
        return ResponseEntity.ok(iotIncidentService.searchIncidents(targetRoomCode, targetStatus, targetSeverity, pageable));
    }

    /** Chi tiết một sự cố. */
    @PostMapping("/details")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('ai.xem'))")
    public ResponseEntity<IotIncidentResponse> getIncidentDetailPost(
            @Valid @RequestBody IotIncidentDetailsRequest request) {
        return ResponseEntity.ok(iotIncidentService.getIncidentById(request.id()));
    }

    /** Xác nhận đã tiếp nhận sự cố (ghi người tiếp nhận). */
    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('ai.xu_ly'))")
    public ResponseEntity<IotIncidentResponse> acknowledgeIncident(@PathVariable String id) {
        User currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(iotIncidentService.acknowledgeIncident(id, currentUser));
    }

    /** Đóng sự cố kèm kết luận đúng/sai cảnh báo để đo độ chính xác của AI. */
    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('ai.xu_ly'))")
    public ResponseEntity<IotIncidentResponse> resolveIncident(
            @PathVariable String id,
            @Valid @RequestBody ResolveIncidentRequest request) {
        User currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(iotIncidentService.resolveIncident(id, request, currentUser));
    }

    /** Trang kết quả sự cố mới nhất trước; trang âm hoặc kích thước ngoài 1–100 bị từ chối. */
    /**
     * Trang sự cố; sắp theo cột bảng nếu có. Cột mức độ sắp theo điểm rủi ro vì mức độ được suy ra
     * từ điểm này, nên thứ tự đúng nghĩa (thấp → nghiêm trọng) thay vì thứ tự chữ cái của enum.
     */
    private Pageable incidentPage(int page, int size, String sortBy, String sortDirection) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trang hoặc số dòng sự cố IoT không hợp lệ");
        }
        return PageRequest.of(page, size, ListSort.resolve(sortBy, sortDirection, Map.of(
                "roomCode", "roomCode",
                "type", "type",
                "severity", "riskScore",
                "riskScore", "riskScore",
                "status", "status",
                "occurrenceCount", "occurrenceCount",
                "lastDetectedAt", "lastDetectedAt"), Sort.by(Sort.Direction.DESC, "createdAt")));
    }
}
