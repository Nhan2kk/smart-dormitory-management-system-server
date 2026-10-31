package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record FloorResponse(
        String id,
        String name,
        String symbol,
        String buildingId,
        String buildingName,
        int rooms,
        int beds,
        double occupancyRate,
        String status,
        String template,
        BigDecimal baseRoomPrice,
        /** "male" | "female" | null (không phân khu giới tính). */
        String gender, fit.se.smartdormitorymanagementsystemserver.dto.common.PriceRange priceRange) {

    public static FloorResponse from(Floor floor, int rooms, int totalBeds, int occupiedBeds) {
        return from(floor,rooms,totalBeds,occupiedBeds,null);
    }
    public static FloorResponse from(Floor floor,int rooms,int totalBeds,int occupiedBeds,
            fit.se.smartdormitorymanagementsystemserver.dto.common.PriceRange priceRange) {
        double occupancyRate = totalBeds == 0
                ? 0.0
                : BigDecimal.valueOf(occupiedBeds * 100.0 / totalBeds)
                        .setScale(1, RoundingMode.HALF_UP)
                        .doubleValue();
        return new FloorResponse(
                floor.getId(),
                floor.getName(),
                floor.getSymbol(),
                floor.getBuilding().getId(),
                floor.getBuilding().getName(),
                rooms,
                totalBeds,
                occupancyRate,
                floor.getStatus().name().toLowerCase(),
                floor.getTemplate(),
                floor.getBaseRoomPrice() != null ? floor.getBaseRoomPrice() : floor.getBuilding().getBaseRoomPrice(),
                floor.getGender() != null ? floor.getGender().toWireValue() : null, priceRange);
    }
}
