package fit.se.smartdormitorymanagementsystemserver.dto.floor;

import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.service.FacilityPricing;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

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
        String gender,
        /** Nguồn giá đang áp dụng: "building" (theo tòa) | "floor" (giá riêng của tầng). */
        String priceSource,
        /** Thời điểm giá tầng thay đổi lần cuối. */
        OffsetDateTime priceUpdatedAt) {

    /** Bản sao với giới tính khác (vd giới tính của tầng trong một kỳ lưu trú). */
    public FloorResponse withGender(String value) {
        return new FloorResponse(id, name, symbol, buildingId, buildingName, rooms, beds, occupancyRate, status,
                template, baseRoomPrice, value, priceSource, priceUpdatedAt);
    }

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
                FacilityPricing.effectiveFloorPrice(floor),
                floor.getGender() != null ? floor.getGender().toWireValue() : null,
                FacilityPricing.effectiveFloorSource(floor).toWireValue(),
                floor.getPriceUpdatedAt());
    }
}
