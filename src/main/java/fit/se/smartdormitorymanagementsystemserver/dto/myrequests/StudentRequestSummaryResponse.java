package fit.se.smartdormitorymanagementsystemserver.dto.myrequests;

import java.time.OffsetDateTime;

/** Tóm tắt một yêu cầu của sinh viên (loại, trạng thái, thời gian). */
public record StudentRequestSummaryResponse(
        String id,
        String kind,
        String summary,
        OffsetDateTime submittedAt,
        String status,
        String billId,
        String billStatus,
        String requestType) {}
