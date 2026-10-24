package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferLocationResponse;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record CheckInRecordResponse(
        String id,
        String registrationId,
        String studentId,
        String roomId,
        String roomCode,
        String bedId,
        String bedCode,
        String building,
        String floor,
        String roomType,
        LocalDate expectedCheckInDate,
        OffsetDateTime actualCheckInDate,
        LocalDate stayStartDate,
        String status,
        List<HandoverAssetResponse> assets,
        Integer initialElectricity,
        Integer initialWater,
        BigDecimal depositPaid,
        boolean hasSignature,
        OffsetDateTime lockedAt,
        String checkInType,
        String roomTransferRequestId,
        RoomTransferLocationResponse previousLocation,
        /** Đơn theo kỳ: nhận phòng từ ngày này (= ngày bắt đầu ở); null nếu không giới hạn. */
        LocalDate availableFrom,
        /** false khi chưa tới ngày bắt đầu ở hoặc giường chưa bàn giao — khóa nút gửi. */
        boolean canSubmit,
        boolean bedHandoverPending) {

    public CheckInRecordResponse withAvailability(LocalDate from, boolean submit, boolean handoverPending) {
        return new CheckInRecordResponse(id, registrationId, studentId, roomId, roomCode, bedId, bedCode, building,
                floor, roomType, expectedCheckInDate, actualCheckInDate, stayStartDate, status, assets,
                initialElectricity, initialWater, depositPaid, hasSignature, lockedAt, checkInType,
                roomTransferRequestId, previousLocation, from, submit, handoverPending);
    }

    public static CheckInRecordResponse from(
            CheckInRecord record, List<HandoverAssetResponse> assets, RoomTransferLocationResponse previousLocation) {
        return new CheckInRecordResponse(
                record.getId(),
                record.getRegistration().getId(),
                record.getStudentId(),
                record.getRoom().getId(),
                record.getRoom().getCode(),
                record.getBed().getId(),
                record.getBed().getCode(),
                record.getRoom().getBuilding().getName(),
                record.getRoom().getFloor().getName(),
                record.getRoom().getType(),
                record.getExpectedCheckInDate(),
                record.getActualCheckInDate(),
                record.getStayStartDate(),
                record.getStatus().name().toLowerCase(),
                assets,
                record.getInitialElectricity(),
                record.getInitialWater(),
                record.getDepositPaid(),
                record.isHasSignature(),
                record.getLockedAt(),
                record.getCheckInType().name().toLowerCase(),
                record.getRoomTransferRequestId(),
                previousLocation,
                null,
                true,
                false);
    }
}
