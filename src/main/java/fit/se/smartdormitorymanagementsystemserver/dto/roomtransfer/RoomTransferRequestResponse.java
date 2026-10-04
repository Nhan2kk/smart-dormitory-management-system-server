package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RequestTimelineItem;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public record RoomTransferRequestResponse(
        String id,
        String studentId,
        String studentCode,
        String studentName,
        String faculty,
        String className,
        String phone,
        String email,
        OffsetDateTime submittedAt,
        String status,
        RoomTransferLocationResponse currentLocation,
        RoomTransferLocationResponse desiredLocation,
        String reason,
        List<AttachmentSummaryResponse> attachments,
        String processedNote,
        String processedBy,
        OffsetDateTime processedAt,
        String originCheckInId,
        OffsetDateTime assetInspectionCompletedAt,
        List<RoomTransferAssetEvaluationResponse> assetEvaluations,
        BigDecimal priceDifferenceAmount,
        BigDecimal compensationAmount,
        boolean settlementRequired,
        OffsetDateTime settlementDueAt,
        List<BillResponse> settlementBills,
        BigDecimal refundAmount,
        boolean refundConfirmed,
        String refundConfirmedBy,
        OffsetDateTime refundConfirmedAt,
        List<AttachmentSummaryResponse> refundProofs,
        OffsetDateTime settledAt,
        OffsetDateTime expiredAt,
        String forcedCompletionNote,
        String forcedCompletionBy,
        OffsetDateTime forcedCompletionAt,
        List<RequestTimelineItem> history,
        String postTransferCheckInId,
        String postTransferCheckInStatus,
        boolean priceDifferenceAcknowledged,
        OffsetDateTime priceDifferenceAcknowledgedAt,
        /** Số tiền chênh lệch sinh viên đã xác nhận (dương = nộp thêm, âm = nhận hoàn). null nếu không có chênh lệch. */
        BigDecimal acknowledgedPriceDifference,
        /** Sinh viên nhận hoàn tiền + tài khoản ngân hàng (modal hoàn tiền, nút copy số tài khoản). */
        RefundRecipientResponse refundRecipient) {

    public static RoomTransferRequestResponse from(
            RoomTransferRequest request,
            List<AttachmentSummaryResponse> attachments,
            List<AttachmentSummaryResponse> refundProofs,
            List<RoomTransferAssetEvaluationResponse> assetEvaluations,
            List<BillResponse> settlementBills,
            CheckInRecord postTransferCheckIn,
            RefundRecipientResponse refundRecipient) {
        return new RoomTransferRequestResponse(
                request.getId(),
                request.getStudentId(),
                request.getStudentCode(),
                request.getStudentName(),
                request.getFaculty(),
                request.getClassName(),
                request.getPhone(),
                request.getEmail(),
                request.getSubmittedAt(),
                request.getStatus().name().toLowerCase(),
                RoomTransferLocationResponse.of(
                        request.getCurrentBuilding(),
                        request.getCurrentFloor(),
                        request.getCurrentRoom(),
                        request.getCurrentBed()),
                RoomTransferLocationResponse.of(
                        request.getDesiredBuilding(),
                        request.getDesiredFloor(),
                        request.getDesiredRoom(),
                        request.getDesiredBed()),
                request.getReason(),
                attachments,
                request.getProcessedNote(),
                request.getProcessedBy(),
                request.getProcessedAt(),
                request.getOriginCheckInId(),
                request.getAssetInspectionCompletedAt(),
                assetEvaluations,
                request.getPriceDifferenceAmount(),
                request.getCompensationAmount(),
                request.isSettlementRequired(),
                request.getSettlementDueAt(),
                settlementBills,
                request.getRefundAmount(),
                request.isRefundConfirmed(),
                request.getRefundConfirmedBy(),
                request.getRefundConfirmedAt(),
                refundProofs,
                request.getSettledAt(),
                request.getExpiredAt(),
                request.getForcedCompletionNote(),
                request.getForcedCompletionBy(),
                request.getForcedCompletionAt(),
                buildHistory(request),
                postTransferCheckIn != null ? postTransferCheckIn.getId() : null,
                postTransferCheckIn != null ? postTransferCheckIn.getStatus().name().toLowerCase() : null,
                request.isPriceDifferenceAcknowledged(),
                request.getPriceDifferenceAcknowledgedAt(),
                request.getAcknowledgedPriceDifference(),
                refundRecipient);
    }

    private static List<RequestTimelineItem> buildHistory(RoomTransferRequest request) {
        List<RequestTimelineItem> history = new ArrayList<>();
        history.add(new RequestTimelineItem("submitted", request.getSubmittedAt(), null));
        switch (request.getStatus()) {
            case PENDING -> history.add(new RequestTimelineItem("awaiting_approval", request.getSubmittedAt(), null));
            case AWAITING_SETTLEMENT -> history.add(new RequestTimelineItem(
                    "awaiting_settlement", request.getAssetInspectionCompletedAt(), request.getProcessedBy()));
            case APPROVED -> history.add(
                    new RequestTimelineItem("approved", request.getSettledAt() != null
                            ? request.getSettledAt()
                            : request.getProcessedAt(), request.getProcessedBy()));
            case REJECTED -> history.add(
                    new RequestTimelineItem("rejected", request.getProcessedAt(), request.getProcessedBy()));
            case EXPIRED -> history.add(
                    new RequestTimelineItem("expired", request.getExpiredAt(), "system"));
        }
        return history;
    }
}
