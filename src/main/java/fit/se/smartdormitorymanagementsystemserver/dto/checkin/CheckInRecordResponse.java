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
        RoomTransferLocationResponse previousLocation) {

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
                previousLocation);
    }
}
