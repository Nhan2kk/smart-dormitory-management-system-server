package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Quy tắc giá Tòa → Tầng → Phòng: "giá cập nhật sau cùng thắng".
 * <ul>
 *   <li>Giá tòa đổi → áp xuống mọi tầng và phòng của tòa (ghi đè cả giá riêng đặt trước đó).</li>
 *   <li>Giá tầng đổi → áp xuống mọi phòng của tầng (ghi đè cả giá riêng của phòng đặt trước đó).</li>
 *   <li>Giá phòng đổi → chỉ đổi phòng đó; lần sửa giá tòa/tầng sau đó sẽ lại ghi đè.</li>
 *   <li>Lưu lại với cùng số tiền (hoặc không gửi giá) không phải bản cập nhật mới: không áp xuống, không đổi nguồn.</li>
 * </ul>
 * Giá tầng/phòng luôn được lưu sẵn (giá đang áp dụng) để lọc, sắp xếp và tính tiền không phải suy lại.
 */
public final class FacilityPricing {
    private FacilityPricing() {}

    /** Thời điểm cập nhật giá (UTC), dùng chung cho cả lượt áp xuống trong một giao dịch. */
    static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Có phải giá mới thật sự (khác số tiền hiện tại) không; null = không gửi giá = không đổi. */
    static boolean changed(BigDecimal current, BigDecimal next) {
        return next != null && (current == null || current.compareTo(next) != 0);
    }

    /** Giá đang áp dụng của tầng (tầng chưa có giá thì theo tòa). */
    public static BigDecimal effectiveFloorPrice(Floor floor) {
        if (floor.getBaseRoomPrice() != null) {
            return floor.getBaseRoomPrice();
        }
        Building building = floor.getBuilding();
        return building != null ? building.getBaseRoomPrice() : null;
    }

    /** Nguồn giá của tầng (dữ liệu cũ chưa có nguồn: suy ra từ việc giá có khác giá tòa không). */
    public static PriceSource effectiveFloorSource(Floor floor) {
        if (floor.getPriceSource() != null) {
            return floor.getPriceSource();
        }
        Building building = floor.getBuilding();
        return floor.getBaseRoomPrice() == null || building == null
                        || !changed(building.getBaseRoomPrice(), floor.getBaseRoomPrice())
                ? PriceSource.BUILDING
                : PriceSource.FLOOR;
    }

    /** Nguồn giá của phòng (dữ liệu cũ chưa có nguồn: suy ra từ việc giá có khác giá tầng không). */
    public static PriceSource effectiveRoomSource(Room room) {
        if (room.getPriceSource() != null) {
            return room.getPriceSource();
        }
        Floor floor = room.getFloor();
        if (floor == null) {
            return PriceSource.ROOM;
        }
        return room.getPrice() == null || !changed(effectiveFloorPrice(floor), room.getPrice())
                ? effectiveFloorSource(floor)
                : PriceSource.ROOM;
    }

    /** Tầng nhận giá tòa. */
    static void inheritBuilding(Floor floor, Building building, OffsetDateTime at) {
        floor.setBaseRoomPrice(building.getBaseRoomPrice());
        floor.setPriceSource(PriceSource.BUILDING);
        floor.setPriceUpdatedAt(at);
    }

    /** Tầng đặt giá riêng. */
    static void setOwnPrice(Floor floor, BigDecimal price, OffsetDateTime at) {
        floor.setBaseRoomPrice(price);
        floor.setPriceSource(PriceSource.FLOOR);
        floor.setPriceUpdatedAt(at);
    }

    /** Phòng nhận giá đang áp dụng của tầng (nguồn giữ theo tầng: BUILDING hoặc FLOOR). */
    static void inheritFloor(Room room, Floor floor, OffsetDateTime at) {
        room.setPrice(effectiveFloorPrice(floor));
        room.setPriceSource(effectiveFloorSource(floor));
        room.setPriceUpdatedAt(at);
    }

    /** Phòng đặt giá riêng. */
    static void setOwnPrice(Room room, BigDecimal price, OffsetDateTime at) {
        room.setPrice(price);
        room.setPriceSource(PriceSource.ROOM);
        room.setPriceUpdatedAt(at);
    }
}
