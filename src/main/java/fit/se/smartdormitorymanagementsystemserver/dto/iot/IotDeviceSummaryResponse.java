package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Số thiết bị IoT theo trạng thái. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IotDeviceSummaryResponse {
    private long totalDevices;
    private long onlineDevices;
    private long offlineDevices;
    private long warningDevices;
}
