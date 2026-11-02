package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;

/** Vị trí (tòa, tầng, phòng, giường) trong yêu cầu chuyển phòng. */
public record RoomTransferLocationResponse(
        String buildingId,
        String building,
        String floorId,
        String floor,
        String roomId,
        String room,
        String bedId,
        String bed) {

    /** Vị trí (tòa, tầng, phòng, giường) từ các entity. */
    public static RoomTransferLocationResponse of(Building building, Floor floor, Room room, Bed bed) {
        if (building == null && room == null) {
            return null;
        }
        return new RoomTransferLocationResponse(
                building != null ? building.getId() : null,
                building != null ? building.getName() : null,
                floor != null ? floor.getId() : null,
                floor != null ? floor.getName() : null,
                room != null ? room.getId() : null,
                room != null ? room.getCode() : null,
                bed != null ? bed.getId() : null,
                bed != null ? bed.getCode() : null);
    }
}
