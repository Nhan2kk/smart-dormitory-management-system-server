package fit.se.smartdormitorymanagementsystemserver.dto.residency;

import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.time.OffsetDateTime;

public record ResidencyRecordResponse(
        String id,
        String code,
        String studentId,
        String studentCode,
        String studentName,
        String recordType,
        String buildingId,
        String buildingName,
        String floorId,
        String floorName,
        String roomId,
        String roomCode,
        String bedId,
        String bedCode,
        String oldBuildingName,
        String oldRoomCode,
        String oldBedCode,
        String registrationId,
        String roomTransferRequestId,
        String roomCheckoutRequestId,
        OffsetDateTime effectiveDate,
        String endedReason,
        /** Thời hạn đăng ký: 6months | 1year. */
        String pricingPeriod,
        /** Ngày hết hạn ở: ngày kết thúc kỳ (đơn theo kỳ) hoặc ngày thanh toán + thời hạn đăng ký (đơn cũ). */
        OffsetDateTime expectedEndDate,
        /** Ngày bắt đầu ở của lần ở (đơn theo kỳ). */
        java.time.LocalDate stayStartDate,
        /** Giá tháng đang áp dụng. */
        java.math.BigDecimal monthlyPrice) {

    public static ResidencyRecordResponse from(ResidencyRecord record) {
        return from(record, null);
    }

    /** Kèm họ tên sinh viên (hồ sơ lưu trú chỉ lưu mã, tên lấy từ tài khoản sinh viên). */
    public static ResidencyRecordResponse from(ResidencyRecord record, String studentName) {
        return new ResidencyRecordResponse(
                record.getId(),
                record.getCode(),
                record.getStudentId(),
                record.getStudentCode(),
                studentName,
                record.getRecordType().toWireValue(),
                record.getBuilding() != null ? record.getBuilding().getId() : null,
                record.getBuilding() != null ? record.getBuilding().getName() : null,
                record.getFloor() != null ? record.getFloor().getId() : null,
                record.getFloor() != null ? record.getFloor().getName() : null,
                record.getRoom() != null ? record.getRoom().getId() : null,
                record.getRoom() != null ? record.getRoom().getCode() : null,
                record.getBed() != null ? record.getBed().getId() : null,
                record.getBed() != null ? record.getBed().getCode() : null,
                record.getOldBuilding() != null ? record.getOldBuilding().getName() : null,
                record.getOldRoom() != null ? record.getOldRoom().getCode() : null,
                record.getOldBed() != null ? record.getOldBed().getCode() : null,
                record.getRegistrationId(),
                record.getRoomTransferRequestId(),
                record.getRoomCheckoutRequestId(),
                record.getEffectiveDate(),
                record.getEndedReason(),
                record.getPricingPeriod() != null ? record.getPricingPeriod().toWireValue() : null,
                record.getExpectedEndDate(),
                record.getStayStartDate(),
                record.getMonthlyPrice());
    }
}
