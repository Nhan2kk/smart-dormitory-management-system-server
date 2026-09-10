package fit.se.smartdormitorymanagementsystemserver.dto.residency;

import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.time.OffsetDateTime;

public record ResidencyRecordResponse(
        String id,
        String code,
        String studentId,
        String studentCode,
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
        String endedReason) {

    public static ResidencyRecordResponse from(ResidencyRecord record) {
        return new ResidencyRecordResponse(
                record.getId(),
                record.getCode(),
                record.getStudentId(),
                record.getStudentCode(),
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
                record.getEndedReason());
    }
}
