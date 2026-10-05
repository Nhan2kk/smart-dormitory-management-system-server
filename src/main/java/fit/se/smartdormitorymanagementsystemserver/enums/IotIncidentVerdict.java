package fit.se.smartdormitorymanagementsystemserver.enums;

/** Kết luận của nhân viên khi đóng sự cố; dùng để đo độ chính xác thực tế của model AI. */
public enum IotIncidentVerdict {
    /** Có sự cố thật (rò nước, quá tải, ...). */
    TRUE_INCIDENT,
    /** Hệ thống báo nhầm: phòng thực tế bình thường. */
    FALSE_ALARM,
    /** Không xác định được. */
    UNKNOWN
}
