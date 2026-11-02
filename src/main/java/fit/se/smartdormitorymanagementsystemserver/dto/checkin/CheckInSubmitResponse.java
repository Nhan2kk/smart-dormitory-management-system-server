package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import java.time.OffsetDateTime;
import java.util.List;

/** Kết quả xác nhận nhận phòng và các yêu cầu sửa chữa tự tạo. */
public record CheckInSubmitResponse(
        OffsetDateTime completedAt, List<GeneratedMaintenanceRequestResponse> maintenanceRequests) {}
