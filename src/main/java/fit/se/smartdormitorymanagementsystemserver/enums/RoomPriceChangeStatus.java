package fit.se.smartdormitorymanagementsystemserver.enums;

/** Vòng đời một lần điều chỉnh giá loại phòng. */
public enum RoomPriceChangeStatus {
    /** Ngày hiệu lực ở tương lai, chờ scheduler áp dụng. */
    SCHEDULED,
    /** Đã đồng bộ giá cho mọi phòng thuộc loại. */
    APPLIED,
    /** Bị hủy trước khi áp dụng, hoặc bị bỏ qua vì đã có mức giá mới hơn. */
    CANCELLED
}
