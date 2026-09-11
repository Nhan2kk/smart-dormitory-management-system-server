package fit.se.smartdormitorymanagementsystemserver.dto.bill;

import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record BillResponse(
        String id,
        String studentId,
        String studentCode,
        String studentName,
        String billType,
        String sourceType,
        String sourceId,
        String title,
        String relatedAsset,
        BigDecimal amount,
        OffsetDateTime dueDate,
        String status,
        String paymentMethod,
        OffsetDateTime paidAt,
        String createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static BillResponse from(Bill bill) {
        return new BillResponse(
                bill.getId(),
                bill.getStudentId(),
                bill.getStudentCode(),
                bill.getStudentName(),
                bill.getBillType().toWireValue(),
                bill.getSourceType().toWireValue(),
                bill.getSourceId(),
                bill.getTitle(),
                bill.getRelatedAsset(),
                bill.getAmount(),
                bill.getDueDate(),
                bill.getStatus().name().toLowerCase(),
                bill.getPaymentMethod(),
                bill.getPaidAt(),
                bill.getCreatedBy(),
                bill.getCreatedAt(),
                bill.getUpdatedAt());
    }
}
