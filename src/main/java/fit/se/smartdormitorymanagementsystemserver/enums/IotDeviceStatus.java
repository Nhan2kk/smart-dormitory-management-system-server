package fit.se.smartdormitorymanagementsystemserver.enums;

public enum IotDeviceStatus {
    ONLINE,
    OFFLINE,
    WARNING;

    public String toWireValue() {
        return name().toLowerCase();
    }
}
