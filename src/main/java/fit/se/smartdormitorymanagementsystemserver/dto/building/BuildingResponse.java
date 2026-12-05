package fit.se.smartdormitorymanagementsystemserver.dto.building;

import fit.se.smartdormitorymanagementsystemserver.models.Building;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/** Tòa nhà kèm số tầng, số phòng và số phòng đang có người. */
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
        long freeBeds,
        /** Thời điểm giá tòa thay đổi lần cuối. */
        OffsetDateTime priceUpdatedAt) {

    /** Bản sao với giới tính khác (vd giới tính các tầng của tòa trong một kỳ lưu trú). */
    public BuildingResponse withGenders(String summary, String value) {
        return new BuildingResponse(id, name, floors, rooms, occupiedRooms, occupancyRate, status, baseRoomPrice,
                summary, value, freeBeds, priceUpdatedAt);
    }

    /** Tòa nhà kèm số tầng, số phòng, số phòng có người (chưa có thống kê giới tính và giường trống). */
    public static BuildingResponse from(Building building, int floors, int rooms, int occupiedRooms) {
        return from(building, floors, rooms, occupiedRooms, null, 0);
    }

    /** Tòa nhà kèm đầy đủ số liệu: tầng, phòng, tỷ lệ lấp đầy, giới tính theo tầng, giường trống. */
    public static BuildingResponse from(
            Building building, int floors, int rooms, int occupiedRooms, String genderSummary, long freeBeds) {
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
                freeBeds,
                building.getPriceUpdatedAt());
    }
}
