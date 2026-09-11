package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceFeedback;
import java.time.OffsetDateTime;
import java.util.List;

public record StudentFeedbackHistoryItemResponse(
        String result, String note, List<AttachmentSummaryResponse> attachments, OffsetDateTime occurredAt) {

    public static StudentFeedbackHistoryItemResponse from(
            SupportMaintenanceFeedback feedback, List<AttachmentSummaryResponse> attachments) {
        return new StudentFeedbackHistoryItemResponse(
                feedback.getResult(), feedback.getNote(), attachments, feedback.getOccurredAt());
    }
}
