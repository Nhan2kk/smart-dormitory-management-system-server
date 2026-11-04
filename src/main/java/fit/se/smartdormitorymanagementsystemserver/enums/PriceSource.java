package fit.se.smartdormitorymanagementsystemserver.enums;

import java.util.Locale;

/**
 * Cấp đã đặt ra giá đang áp dụng của tầng/phòng. Quy tắc "giá cập nhật sau cùng thắng": sửa giá tòa ghi đè mọi tầng,
 * phòng của tòa (nguồn = BUILDING); sửa giá tầng ghi đè mọi phòng của tầng (nguồn = FLOOR); sửa giá phòng chỉ đổi
 * phòng đó (nguồn = ROOM). Lưu lại với giá trị không đổi thì không tính là bản cập nhật mới.
 */
public enum PriceSource {
    BUILDING,
    FLOOR,
    ROOM;

    /** "building" | "floor" | "room" cho API. */
    public String toWireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
