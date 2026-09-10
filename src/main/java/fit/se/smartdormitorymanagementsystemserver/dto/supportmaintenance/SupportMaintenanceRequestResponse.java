package fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance;

import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import java.time.OffsetDateTime;
import java.util.List;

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
        String originCheckInAssetId) {

    public static SupportMaintenanceRequestResponse from(
            SupportMaintenanceRequest request, List<AttachmentSummaryResponse> attachments) {
        return new SupportMaintenanceRequestResponse(
                request.getId(),
                request.getStudentId(),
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
                request.getOriginCheckInAssetId());
    }
}
