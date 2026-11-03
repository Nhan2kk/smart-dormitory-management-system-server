package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RequestTimelineItem;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Yêu cầu trả phòng kèm trạng thái, kiểm tra tài sản và dòng thời gian xử lý. */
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
        /** Ngày sinh viên đề xuất BQL kiểm tra phòng. null với yêu cầu cũ. */
        LocalDate preferredInspectionDate,
        /** Ngày BQL chốt kiểm tra phòng. null khi chưa tiếp nhận. */
        LocalDate inspectionDate,
        String inspectionScheduledBy,
        String inspectionCompletedBy,
        String status,
        String reason,
        String studentNote,
        List<AttachmentSummaryResponse> attachments,
        String processedNote,
        String processedBy,
        OffsetDateTime processedAt,
        /** Không còn dùng tiền cọc — luôn 0, giữ field để tương thích. */
        BigDecimal depositAmount,
        BigDecimal totalIncurredCost,
        BigDecimal totalPaidCost,
        BigDecimal outstandingDebt,
        /** Không còn dùng tiền cọc — luôn 0, giữ field để tương thích. */
        BigDecimal depositRefundAmount,
        /** Không còn dùng tiền cọc — bằng outstandingDebt, giữ field để tương thích. */
        BigDecimal remainingDebtAfterDeposit,
        OffsetDateTime settledAt,
        List<BillResponse> bills,
        List<RequestTimelineItem> history,
        List<RoomCheckoutAssetEvaluationResponse> assetEvaluations,
        OffsetDateTime assetInspectionCompletedAt,
        BigDecimal compensationAmount,
        /** Tiền thuê KTX phải hoàn cho sinh viên (ở chưa hết kỳ đã đóng), tính GỘP trước khi cấn trừ nợ. null nếu không có. */
        BigDecimal rentRefundAmount,
        /** Phần đã cấn trừ vào hoá đơn sinh viên còn nợ (chỉ khi trả phòng). null nếu không có. */
        BigDecimal debtOffsetAmount,
        /** Phần KTX thực chi cho sinh viên sau cấn trừ (có chứng từ hoàn trả). null nếu không có. */
        BigDecimal refundPayoutAmount,
        BigDecimal monthlyRentPrice,
        BigDecimal usedMonths,
        BigDecimal remainingMonths,
        BigDecimal totalMonths,
        boolean refundConfirmed,
        String refundConfirmedBy,
        OffsetDateTime refundConfirmedAt,
        List<AttachmentSummaryResponse> refundProofs,
        boolean settlementRequired,
        String forcedCompletionNote,
        String forcedCompletionBy,
        OffsetDateTime forcedCompletionAt,
        /** Thời điểm sinh viên thật sự rời phòng. null khi chưa — giường giữ đến hết ngày trả phòng dự kiến. */
        OffsetDateTime vacatedAt,
        /** "Chưa hoàn tất công nợ" khi yêu cầu còn chờ tất toán; null khi không còn nợ chặn. */
        String settlementMessage,
        /** Trang công nợ để frontend gắn nút dẫn sinh viên đi thanh toán; chỉ có khi settlementMessage != null. */
        String settlementActionPath,
        /** Sinh viên nhận hoàn tiền + tài khoản ngân hàng (modal hoàn tiền, nút copy số tài khoản). */
        RefundRecipientResponse refundRecipient,
        /** "normal" | "term_end" (Hết kỳ — hệ thống tạo, không tự hết hạn). */
        String requestType) {

    /** Tạo dữ liệu trả về từ entity. */
    public static RoomCheckoutRequestResponse from(SnapshotLocationResolver locations,
            RoomCheckoutRequest request,
            List<AttachmentSummaryResponse> attachments,
            List<AttachmentSummaryResponse> refundProofs,
            List<RoomCheckoutAssetEvaluationResponse> assetEvaluations,
            List<BillResponse> bills,
            RefundRecipientResponse refundRecipient) {
        boolean awaitingDebt = request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT
                && request.getOutstandingDebt() != null
                && request.getOutstandingDebt().signum() > 0;
        return new RoomCheckoutRequestResponse(
                request.getId(),
                request.studentId(),
                request.getStudentCode(),
                request.getStudentName(),
                request.getFaculty(),
                request.getClassName(),
                request.getPhone(),
                request.getEmail(),
                locations.building(request.getLocationSnapshot()).getName(),
                locations.floor(request.getLocationSnapshot()) != null ? locations.floor(request.getLocationSnapshot()).getName() : null,
                request.getRoom().getCode(),
                request.getBed().getCode(),
                request.getSubmittedAt(),
                request.getExpectedCheckoutDate(),
                request.getPreferredInspectionDate(),
                request.getInspectionDate(),
                request.getInspectionScheduledBy(),
                request.getInspectionCompletedBy(),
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
                buildHistory(request),
                assetEvaluations,
                request.getAssetInspectionCompletedAt(),
                request.getCompensationAmount(),
                request.getRentRefundAmount(),
                request.getDebtOffsetAmount(),
                request.getRefundPayoutAmount(),
                request.getMonthlyRentPrice(),
                request.getUsedMonths(),
                request.getRemainingMonths(),
                request.getTotalMonths(),
                request.isRefundConfirmed(),
                request.getRefundConfirmedBy(),
                request.getRefundConfirmedAt(),
                refundProofs,
                request.isSettlementRequired(),
                request.getForcedCompletionNote(),
                request.getForcedCompletionBy(),
                request.getForcedCompletionAt(),
                request.getVacatedAt(),
                awaitingDebt ? "Chưa hoàn tất công nợ" : null,
                awaitingDebt ? "/student/debts" : null,
                refundRecipient,
                request.getRequestType() != null ? request.getRequestType().name().toLowerCase() : "normal");
    }

    /** Dòng thời gian các bước xử lý của yêu cầu. */
    private static List<RequestTimelineItem> buildHistory(RoomCheckoutRequest request) {
        List<RequestTimelineItem> history = new ArrayList<>();
        history.add(new RequestTimelineItem("submitted", request.getSubmittedAt(), null));
        if (request.getInspectionScheduledAt() != null) {
            history.add(new RequestTimelineItem(
                    "inspection_scheduled", request.getInspectionScheduledAt(), request.getInspectionScheduledBy()));
        }
        if (request.getAssetInspectionCompletedAt() != null) {
            history.add(new RequestTimelineItem(
                    "inspected", request.getAssetInspectionCompletedAt(), request.getInspectionCompletedBy()));
        }
        switch (request.getStatus()) {
            case PENDING, INSPECTION_SCHEDULED, INSPECTED -> {}
            case AWAITING_SETTLEMENT -> history.add(new RequestTimelineItem(
                    "awaiting_settlement", request.getAssetInspectionCompletedAt(), request.getInspectionCompletedBy()));
            case APPROVED -> {
                history.add(new RequestTimelineItem(
                        "approved",
                        request.getSettledAt() != null ? request.getSettledAt() : request.getProcessedAt(),
                        request.getProcessedBy()));
                if (request.getVacatedAt() != null) {
                    history.add(new RequestTimelineItem("vacated", request.getVacatedAt(), "system"));
                }
            }
            case REJECTED -> history.add(
                    new RequestTimelineItem("rejected", request.getProcessedAt(), request.getProcessedBy()));
            case EXPIRED -> history.add(new RequestTimelineItem("expired", request.getUpdatedAt(), "system"));
        }
        return history;
    }
}
