package fit.se.smartdormitorymanagementsystemserver.dto.building;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PriceRange;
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
        BigDecimal baseRoomPrice,
        /** Tổng hợp giới tính các tầng: "male" | "female" | "mixed" (tầng nam + tầng nữ) | null (chưa phân khu). */
        String genderSummary,
        /** Giới tính cấu hình ở cấp tòa: "male" | "female" | null (phân khu theo từng tầng). */
        String gender,
        /** Số giường còn trống (AVAILABLE, không tính phòng bảo trì) — gợi ý chỉ tiêu khi cấu hình đợt đăng ký. */
        long freeBeds, PriceRange priceRange) {

    public static BuildingResponse from(Building building, int floors, int rooms, int occupiedRooms) {
        return from(building, floors, rooms, occupiedRooms, null, 0);
    }

    public static BuildingResponse from(
            Building building, int floors, int rooms, int occupiedRooms, String genderSummary, long freeBeds) {
        return from(building,floors,rooms,occupiedRooms,genderSummary,freeBeds,null);
    }

    public static BuildingResponse from(
            Building building,
            int floors,
            int rooms,
            int occupiedRooms,
            String genderSummary,
            long freeBeds,
            PriceRange priceRange) {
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
                building.getBaseRoomPrice(),
                genderSummary,
                building.getGender() != null ? building.getGender().toWireValue() : null,
                freeBeds, priceRange);
    }
}
