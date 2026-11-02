package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RequestTimelineItem;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Yêu cầu sửa chữa kèm trạng thái, chi phí và dòng thời gian xử lý. */
public record SupportMaintenanceRequestResponse(
        String id,
        String studentId,
        String studentCode,
        String studentName,
        String faculty,
        String className,
        String phone,
        String email,
        String title,
        String description,
        String issueType,
        String issueLocation,
        String priority,
        String status,
        String building,
        String room,
        OffsetDateTime submittedAt,
        List<AttachmentSummaryResponse> attachments,
        String processedNote,
        String processedBy,
        OffsetDateTime processedAt,
        String source,
        String originCheckInAssetId,
        OffsetDateTime receivedAt,
        OffsetDateTime repairedAt,
        BigDecimal costAmount,
        String costResponsibility,
        String billId,
        BillResponse bill,
        OffsetDateTime completedAt,
        String completedBy,
        OffsetDateTime studentFeedbackAt,
        String studentFeedbackNote,
        List<AttachmentSummaryResponse> studentFeedbackAttachments,
        List<StudentFeedbackHistoryItemResponse> studentFeedbackHistory,
        int reopenCount,
        List<RequestTimelineItem> history) {

    /** Tạo dữ liệu trả về từ entity. */
    public static SupportMaintenanceRequestResponse from(
            SupportMaintenanceRequest request,
            List<AttachmentSummaryResponse> attachments,
            BillResponse bill,
            List<AttachmentSummaryResponse> studentFeedbackAttachments,
            List<StudentFeedbackHistoryItemResponse> studentFeedbackHistory) {
        return new SupportMaintenanceRequestResponse(
                request.getId(),
                request.studentId(),
                request.getStudentCode(),
                request.getStudentName(),
                request.getFaculty(),
                request.getClassName(),
                request.getPhone(),
                request.getEmail(),
                request.getTitle(),
                request.getDescription(),
                request.getIssueType().toWireValue(),
                request.getIssueLocation().toWireValue(),
                request.getPriority().name().toLowerCase(),
                request.getStatus().name().toLowerCase(),
                request.getBuilding() != null ? request.getBuilding().getName() : null,
                request.getRoom() != null ? request.getRoom().getCode() : null,
                request.getSubmittedAt(),
                attachments,
                request.getProcessedNote(),
                request.getProcessedBy(),
                request.getProcessedAt(),
                request.getSource().toWireValue(),
                request.originCheckInAssetId(),
                request.getReceivedAt(),
                request.getRepairedAt(),
                request.getCostAmount(),
                request.getCostResponsibility() != null ? request.getCostResponsibility().toWireValue() : null,
                request.billId(),
                bill,
                request.getCompletedAt(),
                request.getCompletedBy(),
                request.getStudentFeedbackAt(),
                request.getStudentFeedbackNote(),
                studentFeedbackAttachments,
                studentFeedbackHistory,
                request.getReopenCount(),
                buildHistory(request));
    }

    /** Dòng thời gian các bước xử lý của yêu cầu. */
    private static List<RequestTimelineItem> buildHistory(SupportMaintenanceRequest request) {
        List<RequestTimelineItem> history = new ArrayList<>();
        history.add(new RequestTimelineItem("submitted", request.getSubmittedAt(), null));
        if (request.getReceivedAt() != null) {
            history.add(new RequestTimelineItem("received", request.getReceivedAt(), request.getProcessedBy()));
        }
        if (request.getRepairedAt() != null) {
            history.add(new RequestTimelineItem("repaired", request.getRepairedAt(), request.getProcessedBy()));
        }
        if (request.getStudentFeedbackAt() != null) {
            history.add(new RequestTimelineItem("reopened", request.getStudentFeedbackAt(), request.getStudentName()));
        }
        if (request.getCompletedAt() != null) {
            history.add(new RequestTimelineItem("completed", request.getCompletedAt(), request.getCompletedBy()));
        }
        if (request.getStatus().name().equals("REJECTED") && request.getProcessedAt() != null) {
            history.add(new RequestTimelineItem("rejected", request.getProcessedAt(), request.getProcessedBy()));
        }
        return history;
    }
}
