package fit.se.smartdormitorymanagementsystemserver.dto.room;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.service.FacilityPricing;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Phòng kèm số người ở và danh sách giường. */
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
        /** Nguồn giá đang áp dụng: "building" (theo tòa) | "floor" (theo tầng) | "room" (giá riêng của phòng). */
        String priceSource,
        /** Thời điểm giá phòng thay đổi lần cuối. */
        OffsetDateTime priceUpdatedAt) {

    /** Tạo dữ liệu trả về từ Room. */
    public static RoomResponse from(Room room, int occupants, List<BedResponse> beds) {
        return from(room, occupants, beds, room.getStatus());
    }

    /** Tạo dữ liệu trả về từ Room với trạng thái đã suy ra theo số người ở. */
    public static RoomResponse from(
            Room room, int occupants, List<BedResponse> beds, RoomStatus status) {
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
                status.name().toLowerCase(),
                room.getPrice(),
                room.getNotes(),
                beds,
                room.getFloor().getGender() != null ? room.getFloor().getGender().toWireValue() : null,
                FacilityPricing.effectiveRoomSource(room).toWireValue(),
                room.getPriceUpdatedAt());
    }
}
