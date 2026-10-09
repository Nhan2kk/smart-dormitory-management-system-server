package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import java.time.Instant;
import java.util.List;

/**
 * Sự kiện WebSocket "có số liệu điện nước giờ mới". Chỉ báo phòng nào và mốc giờ nào;
 * client tự gọi lại API điện nước để lấy số liệu (giữ quyền xem như REST).
 */
public record IotTelemetryUpdateEvent(List<IotTelemetryUpdatedRequest.Room> rooms, Instant publishedAt) {}
