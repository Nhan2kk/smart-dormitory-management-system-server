package fit.se.smartdormitorymanagementsystemserver.dto.room;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.math.BigDecimal;
import java.util.List;

public record RoomResponse(
        String id,
        String code,
        String buildingId,
        String buildingName,
        String floorId,
        String floorName,
        String type,
        BigDecimal area,
        int capacity,
        boolean hasBunkBeds,
        int occupants,
        String status,
        BigDecimal price,
        String notes,
        List<BedResponse> beds,
        /** Giới tính của tầng chứa phòng: "male" | "female" | null (không phân khu). */
        String gender,
        String roomTypeId,
        String roomTypeName) {

    public static RoomResponse from(Room room, int occupants, List<BedResponse> beds) {
        return new RoomResponse(
                room.getId(),
                room.getCode(),
                room.getBuilding().getId(),
                room.getBuilding().getName(),
                room.getFloor().getId(),
                room.getFloor().getName(),
                room.getType(),
                room.getArea(),
                room.getCapacity(),
                room.isHasBunkBeds(),
                occupants,
                room.getStatus().name().toLowerCase(),
                room.getPrice(),
                room.getNotes(),
                beds,
                room.getFloor().getGender() != null ? room.getFloor().getGender().toWireValue() : null,
                room.getRoomType() == null ? null : room.getRoomType().getId(),
                room.getRoomType() == null ? null : room.getRoomType().getName());
    }
}
