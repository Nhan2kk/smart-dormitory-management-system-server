package fit.se.smartdormitorymanagementsystemserver.models.chat;

import java.time.Instant;
import java.time.LocalTime;
import java.util.*;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document("chat_settings")
public class ChatSettings {
    public record WorkingHour(int dayOfWeek, LocalTime start, LocalTime end) {}
    @Id private String id = "default";
    private List<WorkingHour> workingHours = defaultHours();
    private String timezone = "Asia/Ho_Chi_Minh";
    private String greeting = "Xin chào! Ban quản lý ký túc xá sẵn sàng hỗ trợ bạn.";
    private String offHoursMessage = "Ban quản lý đã nhận tin, sẽ phản hồi từ {nextOpenAt}.";
    private String emergencyHotline = "";
    private String emergencyNote = "Cháy nổ, mất điện cả tầng, cấp cứu: liên hệ hotline khẩn cấp. Không dùng chat cho tình huống khẩn cấp.";
    private int slowResponseMinutes = 30, autoCloseHours = 48;
    private String updatedById;
    private Instant updatedAt;
    private static List<WorkingHour> defaultHours() {
        List<WorkingHour> result = new ArrayList<>();
        for (int day=1; day<=6; day++) {
            result.add(new WorkingHour(day, LocalTime.of(7,30), LocalTime.of(11,30)));
            result.add(new WorkingHour(day, LocalTime.of(13,30), LocalTime.of(17,0)));
        }
        return result;
    }
}
