package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import java.time.OffsetDateTime;

public record SepayTransactionResponse(long id, String code, String content, String accountNumber,
        long transferAmount, String transferType, OffsetDateTime transactionDate, String processingStatus,
        String reviewReason, String registrationId, String attemptId, OffsetDateTime receivedAt,
        String resolvedBy, OffsetDateTime resolvedAt, String resolutionNote) {
    public static SepayTransactionResponse from(SepayTransaction tx) {
        return new SepayTransactionResponse(tx.getId(), tx.getCode(), tx.getContent(), tx.getAccountNumber(),
                tx.getTransferAmount() == null ? 0 : tx.getTransferAmount(), tx.getTransferType(),
                tx.getTransactionDate(), tx.getProcessingStatus().name(),
                tx.getReviewReason() == null ? null : tx.getReviewReason().name(),
                tx.getRegistrationId(), tx.getAttemptId(), tx.getReceivedAt(),
                tx.getResolvedBy(), tx.getResolvedAt(), tx.getResolutionNote());
    }
}
