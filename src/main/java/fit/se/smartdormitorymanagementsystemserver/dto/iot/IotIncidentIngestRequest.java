package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Sự cố IoT Service gửi sang (loại, mức độ, điểm rủi ro, lý do). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IotIncidentIngestRequest {
    @NotBlank(message = "eventId không được để trống")
    private String eventId;

    @NotBlank(message = "deviceId không được để trống")
    private String deviceId;

    @NotBlank(message = "roomCode không được để trống")
    private String roomCode;

    @Builder.Default
    private String dataSource = "REAL";

    @NotNull(message = "type không được để trống")
    private IotIncidentType type;

    @NotNull(message = "severity không được để trống")
    private IotIncidentSeverity severity;

    @NotNull(message = "riskScore không được để trống")
    private Double riskScore;

    private Double ruleRisk;
    private Double mlElectricRisk;
    private Double mlWaterRisk;

    private OffsetDateTime detectedAt;

    private List<String> readingIds;
    private List<String> reasons;
    private String modelVersion;
}
