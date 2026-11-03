package fit.se.smartdormitorymanagementsystemserver.dto.residency;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Một hồ sơ cư trú (vào ở, chuyển phòng, trả phòng). */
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
        LocalDate stayStartDate,
        /** Giá tháng đang áp dụng. */
        BigDecimal monthlyPrice) {

    /** Tạo dữ liệu trả về từ ResidencyRecord. */
    public static ResidencyRecordResponse from(SnapshotLocationResolver locations, ResidencyRecord record) {
        return from(locations, record, null);
    }

    /** Kèm họ tên sinh viên (hồ sơ lưu trú chỉ lưu mã, tên lấy từ tài khoản sinh viên). */
    public static ResidencyRecordResponse from(SnapshotLocationResolver locations, ResidencyRecord record, String studentName) {
        return new ResidencyRecordResponse(
                record.getId(),
                record.getCode(),
                record.studentId(),
                record.getStudentCode(),
                studentName,
                record.getRecordType().toWireValue(),
                locations.building(record.getLocationSnapshot()) != null ? locations.building(record.getLocationSnapshot()).getId() : null,
                locations.building(record.getLocationSnapshot()) != null ? locations.building(record.getLocationSnapshot()).getName() : null,
                locations.floor(record.getLocationSnapshot()) != null ? locations.floor(record.getLocationSnapshot()).getId() : null,
                locations.floor(record.getLocationSnapshot()) != null ? locations.floor(record.getLocationSnapshot()).getName() : null,
                record.getRoom() != null ? record.getRoom().getId() : null,
                record.getRoom() != null ? record.getRoom().getCode() : null,
                record.getBed() != null ? record.getBed().getId() : null,
                record.getBed() != null ? record.getBed().getCode() : null,
                locations.building(record.getOldLocationSnapshot()) != null ? locations.building(record.getOldLocationSnapshot()).getName() : null,
                record.getOldRoom() != null ? record.getOldRoom().getCode() : null,
                record.getOldBed() != null ? record.getOldBed().getCode() : null,
                record.registrationId(),
                record.roomTransferRequestId(),
                record.roomCheckoutRequestId(),
                record.getEffectiveDate(),
                record.getEndedReason(),
                record.getPricingPeriod() != null ? record.getPricingPeriod().toWireValue() : null,
                record.getExpectedEndDate(),
                record.getStayStartDate(),
                record.getMonthlyPrice());
    }
}
