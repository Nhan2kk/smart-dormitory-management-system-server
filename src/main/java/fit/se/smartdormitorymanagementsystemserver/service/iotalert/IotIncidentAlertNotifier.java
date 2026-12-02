package fit.se.smartdormitorymanagementsystemserver.service.iotalert;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomResidentDirectory;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Gửi thông báo sự cố điện nước của một phòng tới Ban quản lý, nhân viên và sinh viên đang ở phòng
 * (in-app, realtime, web push/mobile qua {@link NotifyService}).
 *
 * <p>Thông báo được ghi theo khóa nguồn + người nhận ({@link IotIncidentAlertStage#sourceId}), nên
 * gọi lại cho cùng lượt (sự cố được cập nhật, gửi lại sau lỗi) không tạo thông báo trùng.
 */
@Component
public class IotIncidentAlertNotifier {
    private static final Logger log = LoggerFactory.getLogger(IotIncidentAlertNotifier.class);
    private static final List<UserRole> STAFF_ROLES = List.of(UserRole.ADMIN, UserRole.EMPLOYEE);
    /** Lỗi của chính thiết bị đo, sinh viên không cần và không thể xử lý nên chỉ báo nhân viên. */
    private static final Set<IotIncidentType> STAFF_ONLY_TYPES =
            EnumSet.of(IotIncidentType.SENSOR_ERROR, IotIncidentType.DEVICE_OFFLINE);

    private final UserRepository userRepository;
    private final RoomResidentDirectory roomResidentDirectory;
    private final NotifyService notifyService;
    private final IotIncidentAlertMessageFactory messageFactory;

    /** Tạo bộ gửi thông báo sự cố IoT. */
    public IotIncidentAlertNotifier(
            UserRepository userRepository,
            RoomResidentDirectory roomResidentDirectory,
            NotifyService notifyService,
            IotIncidentAlertMessageFactory messageFactory) {
        this.userRepository = userRepository;
        this.roomResidentDirectory = roomResidentDirectory;
        this.notifyService = notifyService;
        this.messageFactory = messageFactory;
    }

    /** Gửi thông báo của một lượt sự cố; trả tổng số người nhận. */
    public int notify(IotIncident incident, List<String> reasons, IotIncidentAlertStage stage) {
        List<User> staff = userRepository.findByRoleInAndActiveTrue(STAFF_ROLES).stream()
                .filter(user -> STAFF_ROLES.contains(user.getRole()))
                .toList();
        List<User> residents = roomResidentDirectory.activeResidents(incident.getRoomCode()).stream()
                .filter(user -> user.getRole() == UserRole.STUDENT)
                .toList();
        List<User> students = STAFF_ONLY_TYPES.contains(incident.getType()) ? List.of() : residents;

        if (staff.isEmpty() && students.isEmpty()) {
            log.warn("No active recipients found for incident {}", incident.getId());
            return 0;
        }

        String sourceId = stage.sourceId(incident.getEventId());
        NotifyKind kind = incident.getSeverity() == IotIncidentSeverity.DANGER ? NotifyKind.DANGER : NotifyKind.WARNING;
        NotificationPriority priority = incident.getSeverity() == IotIncidentSeverity.DANGER
                ? NotificationPriority.URGENT
                : NotificationPriority.IMPORTANT;

        if (!staff.isEmpty()) {
            IotIncidentAlertMessage message = messageFactory.forStaff(incident, reasons, stage, residents.size());
            notifyService.createSystemNotify(sourceId, message.title(), message.content(), kind, priority,
                    "/management/iot-incidents/" + incident.getId(), true, staff);
        }
        if (!students.isEmpty()) {
            IotIncidentAlertMessage message = messageFactory.forStudent(incident, stage);
            notifyService.createSystemNotify(sourceId, message.title(), message.content(), kind, priority,
                    "/student/iot-incidents/" + incident.getId(), true, students);
        }
        log.info("Incident {} ({}) notified {} staff and {} students of room {}",
                incident.getId(), stage, staff.size(), students.size(), incident.getRoomCode());
        return staff.size() + students.size();
    }
}
