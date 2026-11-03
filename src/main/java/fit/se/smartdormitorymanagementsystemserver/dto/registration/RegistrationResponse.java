package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Đơn đăng ký kèm trạng thái, giường giữ và hạn thanh toán. */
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
        String cohort,
        /** Kỳ lưu trú của đợt (null với đơn cũ 6/12 tháng). */
        LocalDate termStartDate,
        LocalDate termEndDate,
        /** Ngày bắt đầu ở = max(ngày bắt đầu kỳ, ngày đăng ký); ngày hết hạn ở = ngày kết thúc kỳ. */
        LocalDate stayStartDate,
        LocalDate stayEndDate,
        BigDecimal totalMonths,
        BigDecimal billedMonths,
        BigDecimal monthlyPrice,
        /** Tới ngày bắt đầu ở nhưng giường còn người cũ. */
        boolean bedHandoverPending,
        OffsetDateTime bedHandedOverAt) {

    /** Tạo dữ liệu trả về từ Registration. */
    public static RegistrationResponse from(SnapshotLocationResolver locations, Registration registration) {
        return new RegistrationResponse(
                registration.getId(),
                registration.studentId(),
                registration.getCampaign() != null ? registration.getCampaign().getId() : null,
                registration.getCampaign() != null ? registration.getCampaign().getCode() : null,
                locations.building(registration.getLocationSnapshot()).getId(),
                locations.building(registration.getLocationSnapshot()).getName(),
                locations.floor(registration.getLocationSnapshot()).getId(),
                locations.floor(registration.getLocationSnapshot()).getName(),
                registration.getRoom().getId(),
                registration.getRoom().getCode(),
                registration.getBed().getId(),
                registration.getBed().getCode(),
                registration.getPricingPeriod() != null ? registration.getPricingPeriod().toWireValue() : null,
                registration.getTotalAmount(),
                registration.getStatus().name().toLowerCase(),
                registration.getPaymentDeadline(),
                registration.getPaidAt(),
                registration.getProcessedNote(),
                registration.getProcessedBy(),
                registration.getProcessedAt(),
                registration.getCreatedAt(),
                registration.getUpdatedAt(),
                registration.getCohort(),
                registration.getCampaign() != null ? registration.getCampaign().getStayStartDate() : null,
                registration.getCampaign() != null ? registration.getCampaign().getStayEndDate() : null,
                registration.getStayStartDate(),
                registration.getStayEndDate(),
                registration.getTotalMonths(),
                registration.getBilledMonths(),
                registration.getMonthlyPrice(),
                registration.isBedHandoverPending(),
                registration.getBedHandedOverAt());
    }
}
