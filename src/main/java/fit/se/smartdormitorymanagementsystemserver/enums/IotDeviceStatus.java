package fit.se.smartdormitorymanagementsystemserver.enums;

/** Trạng thái kết nối của thiết bị IoT. */
public enum IotDeviceStatus {
    ONLINE,
    OFFLINE,
    WARNING;

    /** Giá trị gửi qua API (chữ thường). */
    public String toWireValue() {
        return name().toLowerCase();
    }
}
