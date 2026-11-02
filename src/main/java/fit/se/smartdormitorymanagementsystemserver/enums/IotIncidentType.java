package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại sự cố IoT (quá tải, sụt/quá áp, tiêu thụ cao, rò rỉ, lỗi cảm biến, mất kết nối...). */
public enum IotIncidentType {
    NORMAL,
    OVERLOAD,
    VOLTAGE_DROP,
    VOLTAGE_SPIKE,
    ELECTRICITY_ABNORMAL_HIGH,
    LEAK_SUSPECTED,
    WATER_ABNORMAL_HIGH,
    SENSOR_ERROR,
    DEVICE_OFFLINE,
    UNKNOWN_ANOMALY
}
