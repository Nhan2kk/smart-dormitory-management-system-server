package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RegistrationResponse(
        String id,
        String studentId,
        String campaignId,
        String campaignCode,
        String buildingId,
        String buildingName,
        String floorId,
        String floorName,
        String roomId,
        String roomCode,
        String bedId,
        String bedCode,
        String pricingPeriod,
        BigDecimal totalAmount,
        String status,
        OffsetDateTime paymentDeadline,
        OffsetDateTime paidAt,
        String processedNote,
        String processedBy,
        OffsetDateTime processedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        /** Khóa mà đơn chiếm suất trong đợt (vd "2026-2027" hoặc "ALL"); null với đơn cũ. */
        String cohort) {

    public static RegistrationResponse from(Registration registration) {
        return new RegistrationResponse(
                registration.getId(),
                registration.getStudentId(),
                registration.getCampaign() != null ? registration.getCampaign().getId() : null,
                registration.getCampaign() != null ? registration.getCampaign().getCode() : null,
                registration.getBuilding().getId(),
                registration.getBuilding().getName(),
                registration.getFloor().getId(),
                registration.getFloor().getName(),
                registration.getRoom().getId(),
                registration.getRoom().getCode(),
                registration.getBed().getId(),
                registration.getBed().getCode(),
                registration.getPricingPeriod().toWireValue(),
                registration.getTotalAmount(),
                registration.getStatus().name().toLowerCase(),
                registration.getPaymentDeadline(),
                registration.getPaidAt(),
                registration.getProcessedNote(),
                registration.getProcessedBy(),
                registration.getProcessedAt(),
                registration.getCreatedAt(),
                registration.getUpdatedAt(),
                registration.getCohort());
    }
}
