package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotTelemetryUpdateEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotTelemetryUpdatedRequest;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Đẩy dữ liệu IoT realtime qua WebSocket (STOMP):
 * <ul>
 *   <li>Quản lý (ADMIN/EMPLOYEE): {@code /topic/iot/incidents}, {@code /topic/iot/telemetry}.</li>
 *   <li>Sinh viên đang ở phòng liên quan: {@code /user/queue/iot/incidents}, {@code /user/queue/iot/telemetry}.</li>
 * </ul>
 * Lỗi gửi chỉ ghi log, không làm hỏng nghiệp vụ đã lưu.
 */
@Slf4j
@Service
public class IotRealtimePublisher {
    public static final String STAFF_INCIDENTS = "/topic/iot/incidents";
    public static final String STAFF_TELEMETRY = "/topic/iot/telemetry";
    public static final String USER_INCIDENTS = "/queue/iot/incidents";
    public static final String USER_TELEMETRY = "/queue/iot/telemetry";

    private final SimpMessagingTemplate messagingTemplate;
    private final RoomResidentDirectory residentDirectory;

    /** Tạo bộ phát realtime dữ liệu IoT qua WebSocket. */
    public IotRealtimePublisher(SimpMessagingTemplate messagingTemplate, RoomResidentDirectory residentDirectory) {
        this.messagingTemplate = messagingTemplate;
        this.residentDirectory = residentDirectory;
    }

    /** Cảnh báo mới hoặc vừa đổi trạng thái: gửi quản lý và mọi sinh viên đang ở phòng đó. */
    public void publishIncident(IotIncidentResponse incident) {
        send(STAFF_INCIDENTS, incident);
        for (User student : residentDirectory.activeResidents(incident.getRoomCode())) {
            sendToUser(student.getUsername(), USER_INCIDENTS, incident);
        }
    }

    /** Các phòng vừa có số đo giờ mới: quản lý nhận cả danh sách, sinh viên chỉ nhận phòng của mình. */
    public void publishTelemetryUpdates(List<IotTelemetryUpdatedRequest.Room> rooms) {
        Instant now = Instant.now();
        List<IotTelemetryUpdatedRequest.Room> normalized = rooms.stream()
                .map(room -> new IotTelemetryUpdatedRequest.Room(
                        room.roomCode().trim().toUpperCase(Locale.ROOT), room.recordedAt()))
                .toList();
        send(STAFF_TELEMETRY, new IotTelemetryUpdateEvent(normalized, now));
        Map<String, IotTelemetryUpdatedRequest.Room> byCode = normalized.stream()
                .collect(Collectors.toMap(IotTelemetryUpdatedRequest.Room::roomCode, room -> room,
                        (first, second) -> first.recordedAt().isAfter(second.recordedAt()) ? first : second));
        residentDirectory.activeResidents(byCode.keySet()).forEach((code, students) -> {
            IotTelemetryUpdateEvent event = new IotTelemetryUpdateEvent(List.of(byCode.get(code)), now);
            for (User student : students) {
                sendToUser(student.getUsername(), USER_TELEMETRY, event);
            }
        });
    }

    /** Gửi tới kênh chung; lỗi chỉ ghi log. */
    private void send(String destination, Object payload) {
        try {
            messagingTemplate.convertAndSend(destination, payload);
        } catch (Exception exception) {
            log.warn("Cannot publish realtime message to {}", destination, exception);
        }
    }

    /** Gửi tới kênh riêng của một người; lỗi chỉ ghi log. */
    private void sendToUser(String username, String destination, Object payload) {
        try {
            messagingTemplate.convertAndSendToUser(username, destination, payload);
        } catch (Exception exception) {
            log.warn("Cannot publish realtime message {} to {}", destination, username, exception);
        }
    }
}
