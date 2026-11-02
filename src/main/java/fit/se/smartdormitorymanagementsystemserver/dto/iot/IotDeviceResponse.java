package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thiết bị IoT kèm phòng gán và trạng thái kết nối. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IotDeviceResponse {
    private String id;
    private String deviceId;
    private String name;
    private String type;
    private String roomId;
    private String roomCode;
    private boolean physicalInstalled;
    private String buildingCode;
    private Integer floor;
    private String ipAddress;
    private String macAddress;
    private String firmwareVersion;
    private IotDeviceStatus status;
    private OffsetDateTime lastPingAt;
    private Integer rssi;
    private String notes;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
