package fit.se.smartdormitorymanagementsystemserver.service.iotalert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Người nhận và nội dung thông báo khi phòng có sự cố điện nước. */
class IotIncidentAlertNotifierTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoomResidentDirectory residentDirectory = mock(RoomResidentDirectory.class);
    private final NotifyService notifyService = mock(NotifyService.class);
    private final IotIncidentAlertNotifier notifier = new IotIncidentAlertNotifier(
            userRepository, residentDirectory, notifyService, new IotIncidentAlertMessageFactory());

    private final User admin = user("admin-1", UserRole.ADMIN);
    private final User employee = user("emp-1", UserRole.EMPLOYEE);
    private final User studentA = user("stu-1", UserRole.STUDENT);
    private final User studentB = user("stu-2", UserRole.STUDENT);

    @BeforeEach
    void setUp() {
        when(userRepository.findByRoleInAndActiveTrue(anyList())).thenReturn(List.of(admin, employee));
        when(residentDirectory.activeResidents("A101")).thenReturn(List.of(studentA, studentB));
    }

    @Test
    void newIncidentNotifiesStaffAndStudentsOfRoom() {
        int total = notifier.notify(incident(IotIncidentType.LEAK_SUSPECTED, IotIncidentSeverity.WARNING),
                List.of("Lưu lượng nước ban đêm cao"), IotIncidentAlertStage.NEW);

        assertEquals(4, total);
        verify(notifyService).createSystemNotify(eq("evt-1"), anyString(), anyString(), eq(NotifyKind.WARNING),
                eq(NotificationPriority.IMPORTANT), eq("/management/iot-incidents/inc-1"), eq(true),
                eq(List.of(admin, employee)));
        verify(notifyService).createSystemNotify(eq("evt-1"), anyString(), anyString(), eq(NotifyKind.WARNING),
                eq(NotificationPriority.IMPORTANT), eq("/student/iot-incidents/inc-1"), eq(true),
                eq(List.of(studentA, studentB)));
    }

    @Test
    void studentMessageIsPlainVietnameseWithAdvice() {
        notifier.notify(incident(IotIncidentType.LEAK_SUSPECTED, IotIncidentSeverity.WARNING),
                List.of("rule: night_flow"), IotIncidentAlertStage.NEW);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(notifyService).createSystemNotify(anyString(), title.capture(), content.capture(), any(), any(),
                eq("/student/iot-incidents/inc-1"), anyBoolean(), anyList());
        assertEquals("Cảnh báo - phòng A101: Nghi rò rỉ nước", title.getValue());
        assertTrue(content.getValue().contains("khóa van nước"));
        assertTrue(content.getValue().contains("Ban quản lý ký túc xá đã nhận được cảnh báo"));
        assertFalse(content.getValue().contains("LEAK_SUSPECTED"));
        assertFalse(content.getValue().contains("rule: night_flow"), "Lý do kỹ thuật chỉ dành cho nhân viên");
    }

    @Test
    void staffMessageKeepsTechnicalDetails() {
        notifier.notify(incident(IotIncidentType.OVERLOAD, IotIncidentSeverity.DANGER),
                List.of("Công suất vượt 3000W"), IotIncidentAlertStage.NEW);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(notifyService).createSystemNotify(anyString(), title.capture(), content.capture(),
                eq(NotifyKind.DANGER), eq(NotificationPriority.URGENT), eq("/management/iot-incidents/inc-1"),
                anyBoolean(), anyList());
        assertEquals("[Nguy hiểm IoT] Quá tải điện tại phòng A101", title.getValue());
        assertTrue(content.getValue().contains("điểm rủi ro 0.87"));
        assertTrue(content.getValue().contains("• Công suất vượt 3000W"));
        assertTrue(content.getValue().contains("Sinh viên đang ở phòng: 2"));
    }

    @Test
    void escalationUsesSeparateSourceKeySoItIsNotDeduplicatedAway() {
        notifier.notify(incident(IotIncidentType.OVERLOAD, IotIncidentSeverity.DANGER),
                List.of(), IotIncidentAlertStage.ESCALATED);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        verify(notifyService, times(2)).createSystemNotify(eq("evt-1:ESCALATED"), title.capture(), anyString(),
                eq(NotifyKind.DANGER), eq(NotificationPriority.URGENT), anyString(), anyBoolean(), anyList());
        assertTrue(title.getAllValues().get(1).contains("chuyển sang mức nguy hiểm"));
    }

    @Test
    void repeatedNotifyForSameStageReusesSameSourceKey() {
        IotIncident incident = incident(IotIncidentType.WATER_ABNORMAL_HIGH, IotIncidentSeverity.WARNING);
        notifier.notify(incident, List.of(), IotIncidentAlertStage.NEW);
        notifier.notify(incident, List.of(), IotIncidentAlertStage.NEW);

        // NotifyService ghi theo khóa nguồn + người nhận: cùng khóa nên lần hai không tạo bản ghi mới.
        verify(notifyService, times(4)).createSystemNotify(eq("evt-1"), anyString(), anyString(), any(), any(),
                anyString(), anyBoolean(), anyList());
        verify(notifyService, never()).createSystemNotify(eq("evt-1:ESCALATED"), anyString(), anyString(), any(),
                any(), anyString(), anyBoolean(), anyList());
    }

    @Test
    void deviceFaultOnlyNotifiesStaff() {
        notifier.notify(incident(IotIncidentType.DEVICE_OFFLINE, IotIncidentSeverity.WARNING),
                List.of(), IotIncidentAlertStage.NEW);

        verify(notifyService).createSystemNotify(anyString(), anyString(), anyString(), any(), any(),
                eq("/management/iot-incidents/inc-1"), anyBoolean(), anyList());
        verify(notifyService, never()).createSystemNotify(anyString(), anyString(), anyString(), any(), any(),
                eq("/student/iot-incidents/inc-1"), anyBoolean(), anyList());
    }

    @Test
    void emptyRoomStillNotifiesStaff() {
        when(residentDirectory.activeResidents("A101")).thenReturn(List.of());

        int total = notifier.notify(incident(IotIncidentType.ELECTRICITY_ABNORMAL_HIGH, IotIncidentSeverity.WARNING),
                List.of(), IotIncidentAlertStage.NEW);

        assertEquals(2, total);
        verify(notifyService, times(1)).createSystemNotify(anyString(), anyString(), anyString(), any(), any(),
                anyString(), anyBoolean(), anyList());
    }

    @Test
    void nonStudentAccountsInResidentListAreIgnored() {
        when(residentDirectory.activeResidents("A101")).thenReturn(List.of(studentA, employee));

        notifier.notify(incident(IotIncidentType.LEAK_SUSPECTED, IotIncidentSeverity.WARNING),
                List.of(), IotIncidentAlertStage.NEW);

        verify(notifyService).createSystemNotify(anyString(), anyString(), anyString(), any(), any(),
                eq("/student/iot-incidents/inc-1"), anyBoolean(), eq(List.of(studentA)));
    }

    private static IotIncident incident(IotIncidentType type, IotIncidentSeverity severity) {
        OffsetDateTime detectedAt = OffsetDateTime.of(2026, 12, 3, 1, 30, 0, 0, ZoneOffset.UTC);
        return IotIncident.builder()
                .id("inc-1")
                .eventId("evt-1")
                .deviceId("ESP32-A101")
                .roomCode("A101")
                .type(type)
                .severity(severity)
                .riskScore(0.87)
                .firstDetectedAt(detectedAt)
                .lastDetectedAt(detectedAt)
                .build();
    }

    private static User user(String id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        return user;
    }
}
