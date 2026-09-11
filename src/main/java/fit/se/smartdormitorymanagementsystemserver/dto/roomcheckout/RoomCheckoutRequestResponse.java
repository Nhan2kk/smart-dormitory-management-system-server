package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RequestTimelineItem;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public record RoomCheckoutRequestResponse(
        String id,
        String studentId,
        String studentCode,
        String studentName,
        String faculty,
        String className,
        String phone,
        String email,
        String building,
        String floor,
        String room,
        String bed,
        OffsetDateTime submittedAt,
        LocalDate expectedCheckoutDate,
        String status,
        String reason,
        String studentNote,
        List<AttachmentSummaryResponse> attachments,
        String processedNote,
        String processedBy,
        OffsetDateTime processedAt,
        BigDecimal depositAmount,
        BigDecimal totalIncurredCost,
        BigDecimal totalPaidCost,
        BigDecimal outstandingDebt,
        BigDecimal depositRefundAmount,
        BigDecimal remainingDebtAfterDeposit,
        OffsetDateTime settledAt,
        List<BillResponse> bills,
        List<RequestTimelineItem> history) {

    public static RoomCheckoutRequestResponse from(
            RoomCheckoutRequest request, List<AttachmentSummaryResponse> attachments, List<BillResponse> bills) {
        return new RoomCheckoutRequestResponse(
                request.getId(),
                request.getStudentId(),
                request.getStudentCode(),
                request.getStudentName(),
                request.getFaculty(),
                request.getClassName(),
                request.getPhone(),
                request.getEmail(),
                request.getBuilding().getName(),
                request.getFloor() != null ? request.getFloor().getName() : null,
                request.getRoom().getCode(),
                request.getBed().getCode(),
                request.getSubmittedAt(),
                request.getExpectedCheckoutDate(),
                request.getStatus().name().toLowerCase(),
                request.getReason(),
                request.getStudentNote(),
                attachments,
                request.getProcessedNote(),
                request.getProcessedBy(),
                request.getProcessedAt(),
                request.getDepositAmount(),
                request.getTotalIncurredCost(),
                request.getTotalPaidCost(),
                request.getOutstandingDebt(),
                request.getDepositRefundAmount(),
                request.getRemainingDebtAfterDeposit(),
                request.getSettledAt(),
                bills,
                buildHistory(request));
    }

    private static List<RequestTimelineItem> buildHistory(RoomCheckoutRequest request) {
        List<RequestTimelineItem> history = new ArrayList<>();
        history.add(new RequestTimelineItem("submitted", request.getSubmittedAt(), null));
        switch (request.getStatus()) {
            case PENDING -> history.add(new RequestTimelineItem("awaiting_approval", request.getSubmittedAt(), null));
            case APPROVED -> history.add(
                    new RequestTimelineItem("approved", request.getProcessedAt(), request.getProcessedBy()));
            case REJECTED -> history.add(
                    new RequestTimelineItem("rejected", request.getProcessedAt(), request.getProcessedBy()));
        }
        return history;
    }
}
