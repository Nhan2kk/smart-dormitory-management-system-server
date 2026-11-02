package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin thiết bị IoT khi đăng ký/sửa. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IotDeviceRequest {
    @NotBlank(message = "Mã thiết bị không được để trống")
    private String deviceId;

    @NotBlank(message = "Tên thiết bị không được để trống")
    private String name;

    private String type;
    private String roomId;
    private String roomCode;
    private Boolean physicalInstalled;
    private String buildingCode;
    private Integer floor;
    private String ipAddress;
    private String macAddress;
    private String firmwareVersion;
    private IotDeviceStatus status;
    private String notes;
}
