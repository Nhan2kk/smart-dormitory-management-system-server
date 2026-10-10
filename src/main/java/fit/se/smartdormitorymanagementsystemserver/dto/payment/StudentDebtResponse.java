package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/**
 * Một khoản trên màn công nợ của sinh viên.
 *
 * @param sourceType REGISTRATION (thanh toán qua đơn đăng ký) | BILL (thanh toán qua hoá đơn)
 * @param status     paid | unpaid | overdue
 * @param dueSoon    còn nợ và đến hạn trong 7 ngày tới
 * @param daysLeft   số ngày còn lại tới hạn theo lịch Việt Nam (âm khi quá hạn); null nếu không có hạn
 * @param payable    sinh viên có thể thanh toán ngay bằng QR
 */
public record StudentDebtResponse(
        String id,
        String sourceType,
        String code,
        String title,
        String chargeType,
        long amount,
        String status,
        boolean dueSoon,
        Integer daysLeft,
        OffsetDateTime dueDate,
        OffsetDateTime createdAt,
        OffsetDateTime paidAt,
        String method,
        String transactionCode,
        String referenceCode,
        boolean payable) {}
