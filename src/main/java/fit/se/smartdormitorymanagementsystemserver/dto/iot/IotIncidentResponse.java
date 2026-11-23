package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Sự cố IoT kèm trạng thái xử lý. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IotIncidentResponse {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private String id;
    private String eventId;
    private String deviceId;
    private String roomCode;
    private String roomId;
    private String dataSource;
    private IotIncidentType type;
    private IotIncidentSeverity severity;
    private Double riskScore;
    private Double ruleRisk;
    private Double mlElectricRisk;
    private Double mlWaterRisk;
    private IotIncidentStatus status;
    private OffsetDateTime firstDetectedAt;
    private OffsetDateTime lastDetectedAt;
    private int occurrenceCount;
    private List<String> readingIds;
    private List<String> reasons;
    private String modelVersion;
    private String notificationStatus;
    private String acknowledgedBy;
    private OffsetDateTime acknowledgedAt;
    private String resolvedBy;
    private OffsetDateTime resolvedAt;
    private String resolutionNote;
    private String verdict;
    private String verdictBy;
    private OffsetDateTime verdictAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /** Tạo dữ liệu trả về từ IotIncident. */
    public static IotIncidentResponse from(IotIncident entity) {
        if (entity == null) {
            return null;
        }

        List<String> readingIds = parseJsonList(entity.getReadingIdsJson());
        List<String> reasons = parseJsonList(entity.getReasonsJson());

        return IotIncidentResponse.builder()
                .id(entity.getId())
                .eventId(entity.getEventId())
                .deviceId(entity.getDeviceId())
                .roomCode(entity.getRoomCode())
                .roomId(entity.roomId())
                .dataSource(entity.getDataSource())
                .type(entity.getType())
                .severity(entity.getSeverity())
                .riskScore(entity.getRiskScore())
                .ruleRisk(entity.getRuleRisk())
                .mlElectricRisk(entity.getMlElectricRisk())
                .mlWaterRisk(entity.getMlWaterRisk())
                .status(entity.getStatus())
                .firstDetectedAt(entity.getFirstDetectedAt())
                .lastDetectedAt(entity.getLastDetectedAt())
                .occurrenceCount(entity.getOccurrenceCount())
                .readingIds(readingIds)
                .reasons(reasons)
                .modelVersion(entity.getModelVersion())
                .notificationStatus(entity.getNotificationStatus())
                .acknowledgedBy(entity.acknowledgedById())
                .acknowledgedAt(entity.getAcknowledgedAt())
                .resolvedBy(entity.resolvedByName())
                .resolvedAt(entity.getResolvedAt())
                .resolutionNote(entity.getResolutionNote())
                .verdict(entity.getVerdict() != null ? entity.getVerdict().name() : null)
                .verdictBy(entity.verdictById())
                .verdictAt(entity.getVerdictAt())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    /** Đọc danh sách chuỗi lưu dạng JSON; lỗi thì trả danh sách rỗng. */
    private static List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return OBJECT_MAPPER.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return Collections.singletonList(json);
        }
    }
}
