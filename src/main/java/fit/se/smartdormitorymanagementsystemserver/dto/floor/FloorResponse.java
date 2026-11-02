package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Tầng kèm số phòng, tổng giường và giường đang có người. */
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
        String gender) {

    /** Tạo dữ liệu trả về từ Floor. */
    public static FloorResponse from(Floor floor, int rooms, int totalBeds, int occupiedBeds) {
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
                floor.getGender() != null ? floor.getGender().toWireValue() : null);
    }
}
