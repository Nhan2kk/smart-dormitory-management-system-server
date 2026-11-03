package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RequestTimelineItem;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Yêu cầu chuyển phòng kèm vị trí cũ/mới, trạng thái và dòng thời gian xử lý. */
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
        RefundRecipientResponse refundRecipient,
        /** Ngày sinh viên đề xuất BQL kiểm tra tài sản phòng cũ. null với yêu cầu cũ. */
        LocalDate preferredInspectionDate,
        /** Ngày BQL chốt kiểm tra tài sản phòng cũ. null khi chưa tiếp nhận. */
        LocalDate inspectionDate,
        String inspectionScheduledBy,
        OffsetDateTime inspectionScheduledAt,
        String inspectionCompletedBy) {

    /** Tạo dữ liệu trả về từ entity. */
    public static RoomTransferRequestResponse from(SnapshotLocationResolver locations,
            RoomTransferRequest request,
            List<AttachmentSummaryResponse> attachments,
            List<AttachmentSummaryResponse> refundProofs,
            List<RoomTransferAssetEvaluationResponse> assetEvaluations,
            List<BillResponse> settlementBills,
            CheckInRecord postTransferCheckIn,
            RefundRecipientResponse refundRecipient) {
        return new RoomTransferRequestResponse(
                request.getId(),
                request.studentId(),
                request.getStudentCode(),
                request.getStudentName(),
                request.getFaculty(),
                request.getClassName(),
                request.getPhone(),
                request.getEmail(),
                request.getSubmittedAt(),
                request.getStatus().name().toLowerCase(),
                RoomTransferLocationResponse.of(
                        locations.building(request.getCurrentLocationSnapshot()),
                        locations.floor(request.getCurrentLocationSnapshot()),
                        request.getCurrentRoom(),
                        request.getCurrentBed()),
                RoomTransferLocationResponse.of(
                        locations.building(request.getDesiredLocationSnapshot()),
                        locations.floor(request.getDesiredLocationSnapshot()),
                        request.getDesiredRoom(),
                        request.getDesiredBed()),
                request.getReason(),
                attachments,
                request.getProcessedNote(),
                request.getProcessedBy(),
                request.getProcessedAt(),
                request.originCheckInId(),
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
                refundRecipient,
                request.getPreferredInspectionDate(),
                request.getInspectionDate(),
                request.getInspectionScheduledBy(),
                request.getInspectionScheduledAt(),
                request.getInspectionCompletedBy());
    }

    /** Dòng thời gian các bước xử lý của yêu cầu. */
    private static List<RequestTimelineItem> buildHistory(RoomTransferRequest request) {
        List<RequestTimelineItem> history = new ArrayList<>();
        history.add(new RequestTimelineItem("submitted", request.getSubmittedAt(), null));
        if (request.getInspectionScheduledAt() != null) {
            history.add(new RequestTimelineItem(
                    "inspection_scheduled", request.getInspectionScheduledAt(), request.getInspectionScheduledBy()));
        }
        // inspectionCompletedBy chỉ có ở luồng mới (kiểm tra là bước riêng); yêu cầu cũ kiểm tra gộp lúc duyệt.
        if (request.getInspectionCompletedBy() != null && request.getAssetInspectionCompletedAt() != null) {
            history.add(new RequestTimelineItem(
                    "inspected", request.getAssetInspectionCompletedAt(), request.getInspectionCompletedBy()));
        }
        switch (request.getStatus()) {
            case PENDING -> history.add(new RequestTimelineItem("awaiting_approval", request.getSubmittedAt(), null));
            case INSPECTION_SCHEDULED, INSPECTED -> {}
            case AWAITING_SETTLEMENT -> history.add(new RequestTimelineItem(
                    "awaiting_settlement", request.getProcessedAt(), request.getProcessedBy()));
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
