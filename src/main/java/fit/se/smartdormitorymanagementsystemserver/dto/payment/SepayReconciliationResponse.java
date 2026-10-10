package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/**
 * Một giao dịch SePay thuộc hệ thống (khớp mã thanh toán do hệ thống sinh), kèm khoản cần thu
 * và sinh viên liên quan để đối chiếu.
 *
 * @param status MATCHED (đã khớp, thành công) | REVIEW_REQUIRED (cần xử lý) | RESOLVED (đã xử lý thủ công)
 */
public record SepayReconciliationResponse(
        long id,
        OffsetDateTime transactionDate,
        OffsetDateTime receivedAt,
        String gateway,
        String paymentCode,
        String content,
        String referenceCode,
        long transferAmount,
        Long expectedAmount,
        String status,
        String reviewReason,
        String registrationId,
        String studentCode,
        String studentName,
        String room,
        String building,
        String resolvedBy,
        OffsetDateTime resolvedAt,
        String resolutionNote) {}
