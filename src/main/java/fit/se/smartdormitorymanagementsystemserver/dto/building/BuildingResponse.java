package fit.se.smartdormitorymanagementsystemserver.dto.building;

import fit.se.smartdormitorymanagementsystemserver.models.Building;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record BuildingResponse(
        String id,
        String name,
        int floors,
        int rooms,
        int occupiedRooms,
        double occupancyRate,
        String status,
        BigDecimal baseRoomPrice) {

    public static BuildingResponse from(Building building, int floors, int rooms, int occupiedRooms) {
        double occupancyRate = rooms == 0
                ? 0.0
                : BigDecimal.valueOf(occupiedRooms * 100.0 / rooms)
                        .setScale(1, RoundingMode.HALF_UP)
                        .doubleValue();
        return new BuildingResponse(
                building.getId(),
                building.getName(),
                floors,
                rooms,
                occupiedRooms,
                occupancyRate,
                building.getStatus().name().toLowerCase(),
                building.getBaseRoomPrice());
    }
}
