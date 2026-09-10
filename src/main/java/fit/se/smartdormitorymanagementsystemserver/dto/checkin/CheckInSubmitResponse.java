package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import java.time.OffsetDateTime;
import java.util.List;

public record CheckInSubmitResponse(
        OffsetDateTime completedAt, List<GeneratedMaintenanceRequestResponse> maintenanceRequests) {}
