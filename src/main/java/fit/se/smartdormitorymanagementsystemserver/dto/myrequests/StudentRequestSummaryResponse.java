package fit.se.smartdormitorymanagementsystemserver.dto.myrequests;

import java.time.OffsetDateTime;

public record StudentRequestSummaryResponse(
        String id,
        String kind,
        String summary,
        OffsetDateTime submittedAt,
        String status,
        String billId,
        String billStatus,
        String requestType) {}
