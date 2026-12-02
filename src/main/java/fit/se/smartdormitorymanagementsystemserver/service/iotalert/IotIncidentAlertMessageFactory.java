package fit.se.smartdormitorymanagementsystemserver.service.iotalert;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Soạn nội dung thông báo sự cố điện nước: bản cho Ban quản lý/nhân viên kèm số liệu kỹ thuật,
 * bản cho sinh viên viết dễ hiểu kèm việc nên làm.
 */
@Component
public class IotIncidentAlertMessageFactory {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");
    private static final String DANGER_ELECTRIC_ADVICE = "Nếu ngửi thấy mùi khét, thấy khói hoặc tia lửa điện, "
            + "hãy ngắt cầu dao, rời khỏi phòng và báo ngay cho Ban quản lý.";

    /** Thông báo cho Ban quản lý và nhân viên. */
    public IotIncidentAlertMessage forStaff(
            IotIncident incident, List<String> reasons, IotIncidentAlertStage stage, int residentCount) {
        String label = typeLabel(incident.getType());
        String title = stage == IotIncidentAlertStage.ESCALATED
                ? String.format("[Nguy hiểm IoT] Sự cố %s tại phòng %s chuyển sang mức nguy hiểm",
                        lowerFirst(label), incident.getRoomCode())
                : String.format("%s %s tại phòng %s", staffTag(incident.getSeverity()), label, incident.getRoomCode());

        StringBuilder content = new StringBuilder();
        content.append("Mức độ: ").append(severityLabel(incident.getSeverity()));
        if (incident.getRiskScore() != null) {
            content.append(String.format(Locale.ROOT, " (điểm rủi ro %.2f)", incident.getRiskScore()));
        }
        content.append('\n');
        content.append("Phát hiện lúc: ").append(formatTime(detectedAt(incident, stage))).append('\n');
        content.append("Thiết bị: ").append(incident.getDeviceId());
        if ("SIMULATED".equalsIgnoreCase(incident.getDataSource())) {
            content.append(" (dữ liệu mô phỏng)");
        }
        content.append('\n');
        content.append("Sinh viên đang ở phòng: ").append(residentCount).append('\n');
        if (reasons != null && !reasons.isEmpty()) {
            content.append("Nguyên nhân nhận diện:\n");
            reasons.forEach(reason -> content.append("• ").append(reason).append('\n'));
        }
        return new IotIncidentAlertMessage(title, content.toString().trim());
    }

    /** Thông báo cho sinh viên đang ở phòng có sự cố. */
    public IotIncidentAlertMessage forStudent(IotIncident incident, IotIncidentAlertStage stage) {
        String label = typeLabel(incident.getType());
        boolean danger = incident.getSeverity() == IotIncidentSeverity.DANGER;
        String title;
        if (stage == IotIncidentAlertStage.ESCALATED) {
            title = String.format("Khẩn cấp - phòng %s: %s đã chuyển sang mức nguy hiểm",
                    incident.getRoomCode(), lowerFirst(label));
        } else {
            title = String.format("%s - phòng %s: %s", danger ? "Khẩn cấp" : "Cảnh báo", incident.getRoomCode(), label);
        }

        StringBuilder content = new StringBuilder();
        content.append(String.format("Hệ thống giám sát điện nước phát hiện %s tại phòng %s của bạn lúc %s.",
                lowerFirst(label), incident.getRoomCode(), formatTime(detectedAt(incident, stage))));
        content.append('\n').append("Mức độ: ").append(severityLabel(incident.getSeverity())).append('.');
        content.append('\n').append("Bạn nên: ").append(studentAdvice(incident.getType()));
        if (danger && isElectrical(incident.getType())) {
            content.append('\n').append(DANGER_ELECTRIC_ADVICE);
        }
        content.append('\n').append("Ban quản lý ký túc xá đã nhận được cảnh báo và sẽ kiểm tra, xử lý sớm.");
        return new IotIncidentAlertMessage(title, content.toString());
    }

    /** Tên loại sự cố tiếng Việt. */
    public String typeLabel(IotIncidentType type) {
        if (type == null) {
            return "Bất thường điện nước";
        }
        return switch (type) {
            case OVERLOAD -> "Quá tải điện";
            case VOLTAGE_DROP -> "Điện áp bị sụt";
            case VOLTAGE_SPIKE -> "Điện áp tăng đột ngột";
            case ELECTRICITY_ABNORMAL_HIGH -> "Tiêu thụ điện cao bất thường";
            case LEAK_SUSPECTED -> "Nghi rò rỉ nước";
            case WATER_ABNORMAL_HIGH -> "Tiêu thụ nước cao bất thường";
            case SENSOR_ERROR -> "Lỗi cảm biến đo";
            case DEVICE_OFFLINE -> "Thiết bị đo mất kết nối";
            case UNKNOWN_ANOMALY, NORMAL -> "Bất thường điện nước";
        };
    }

    /** Việc sinh viên nên làm theo loại sự cố. */
    private String studentAdvice(IotIncidentType type) {
        if (type == null) {
            return defaultAdvice();
        }
        return switch (type) {
            case OVERLOAD -> "tắt bớt các thiết bị công suất lớn (bình nóng lạnh, máy sấy tóc, bếp điện, ấm siêu tốc...) "
                    + "và không cắm nhiều thiết bị chung một ổ điện.";
            case VOLTAGE_DROP, VOLTAGE_SPIKE -> "rút phích các thiết bị điện tử (laptop, sạc điện thoại, quạt...) "
                    + "cho đến khi điện ổn định trở lại.";
            case ELECTRICITY_ABNORMAL_HIGH -> "tắt các thiết bị không dùng đến (điều hòa, đèn, bình nóng lạnh...) "
                    + "để tránh lãng phí và hóa đơn điện tăng cao.";
            case LEAK_SUSPECTED -> "kiểm tra vòi nước, bồn cầu và đường ống trong phòng; nếu thấy rò rỉ hãy khóa van nước "
                    + "và báo cho Ban quản lý.";
            case WATER_ABNORMAL_HIGH -> "kiểm tra và khóa các vòi nước chưa tắt để tránh lãng phí và hóa đơn nước tăng cao.";
            case SENSOR_ERROR, DEVICE_OFFLINE -> "không tự ý tháo hoặc rút thiết bị đo trong phòng; "
                    + "Ban quản lý sẽ kiểm tra thiết bị.";
            case UNKNOWN_ANOMALY, NORMAL -> defaultAdvice();
        };
    }

    private String defaultAdvice() {
        return "kiểm tra các thiết bị điện, nước trong phòng và báo Ban quản lý nếu thấy điều gì bất thường.";
    }

    private boolean isElectrical(IotIncidentType type) {
        return type == IotIncidentType.OVERLOAD
                || type == IotIncidentType.VOLTAGE_DROP
                || type == IotIncidentType.VOLTAGE_SPIKE
                || type == IotIncidentType.ELECTRICITY_ABNORMAL_HIGH;
    }

    private String staffTag(IotIncidentSeverity severity) {
        return severity == IotIncidentSeverity.DANGER ? "[Nguy hiểm IoT]" : "[Cảnh báo IoT]";
    }

    private String severityLabel(IotIncidentSeverity severity) {
        if (severity == null) {
            return "Cần chú ý";
        }
        return switch (severity) {
            case INFO -> "Thông tin";
            case WARNING -> "Cần chú ý";
            case DANGER -> "Nguy hiểm";
        };
    }

    private OffsetDateTime detectedAt(IotIncident incident, IotIncidentAlertStage stage) {
        OffsetDateTime time = stage == IotIncidentAlertStage.ESCALATED && incident.getLastDetectedAt() != null
                ? incident.getLastDetectedAt()
                : incident.getFirstDetectedAt();
        return time != null ? time : OffsetDateTime.now();
    }

    private String formatTime(OffsetDateTime time) {
        return time.atZoneSameInstant(VN_ZONE).format(TIME_FORMAT);
    }

    private String lowerFirst(String text) {
        return text.isEmpty() ? text : Character.toLowerCase(text.charAt(0)) + text.substring(1);
    }
}
