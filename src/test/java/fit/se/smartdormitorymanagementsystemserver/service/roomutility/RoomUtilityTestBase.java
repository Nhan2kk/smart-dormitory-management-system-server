package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import fit.se.smartdormitorymanagementsystemserver.service.payment.*;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

/**
 * Dựng toàn bộ các lớp điện nước phòng thật, chỉ giả lập repository và dịch vụ bên ngoài. Phòng
 * "room" (A101) có hai thành viên s1 (trưởng phòng) và s2; người đang đăng nhập là {@link #actor}.
 */
@ExtendWith(MockitoExtension.class)
abstract class RoomUtilityTestBase {
  /** Thời điểm cố định dùng cho các test theo mốc thời gian. */
  static final Instant NOW = Instant.parse("2026-11-05T03:00:00Z");

  @Mock RoomRepository rooms;
  @Mock BedRepository beds;
  @Mock UserRepository users;
  @Mock RoomUtilityAccountRepository accounts;
  @Mock RoomUtilityScheduleRepository schedules;
  @Mock RoomUtilityBillRepository bills;
  @Mock RoomUtilityHandoverRepository handovers;
  @Mock RoomUtilityPaymentAttemptRepository attempts;
  @Mock CurrentUserService current;
  @Mock UtilityTelemetryClient telemetry;
  @Mock UtilityTariffService pricing;
  @Mock RoomUtilityNotificationRepository outbox;
  @Mock AuditLogService audit;
  @Mock PaymentCodeGenerator codes;
  @Mock VietQrUrlBuilder qr;
  @Mock RoomUtilityReportRepository reports;
  @Mock RoomUtilityViolationRepository violations;
  @Mock RoomUtilityDisciplineProposalRepository proposals;
  @Mock AttachmentService attachments;
  @Mock CheckInRecordRepository checkIns;

  BillMilestoneCalculator calculator;
  RoomUtilityClock clock;
  RoomUtilityDirectory directory;
  RoomUtilityNotifier notifier;
  RoomUtilityScheduleService scheduleService;
  RoomUtilityDisciplineService discipline;
  RoomUtilitySuspensionService suspension;
  RoomUtilityViolationService violationService;
  RoomUtilityEscalationService escalation;
  RoomUtilityReportService reportService;
  RoomUtilityBillAssembler assembler;
  RoomUtilityService service;

  RoomUtilityAccount account;
  Room room;
  User actor;

  @BeforeEach
  void wire() {
    var config = new SepayProperties();
    config.setEnabled(true);
    calculator = new BillMilestoneCalculator(EntityReferenceFixtures.resolver());
    clock = new RoomUtilityClock();
    directory = new RoomUtilityDirectory(beds, users, accounts);
    notifier = new RoomUtilityNotifier(EntityReferenceFixtures.resolver(), outbox, directory, audit, current);
    scheduleService = new RoomUtilityScheduleService(EntityReferenceFixtures.resolver(), schedules, calculator, current, notifier, directory);
    discipline = new RoomUtilityDisciplineService(EntityReferenceFixtures.resolver(), proposals, violations, directory, notifier, current);
    suspension = new RoomUtilitySuspensionService(EntityReferenceFixtures.resolver(), bills, rooms, notifier, current);
    violationService =
        new RoomUtilityViolationService(EntityReferenceFixtures.resolver(),
            violations, reports, directory, notifier, discipline, suspension, calculator, current);
    escalation =
        new RoomUtilityEscalationService(
            bills, reports, scheduleService, calculator, notifier, violationService, discipline);
    reportService =
        new RoomUtilityReportService(EntityReferenceFixtures.resolver(),
            reports, bills, directory, notifier, escalation, current, clock);
    assembler =
        new RoomUtilityBillAssembler(
            directory,
            calculator,
            reports,
            reportService,
            violationService,
            attachments,
            current,
            clock);
    service =
        new RoomUtilityService(EntityReferenceFixtures.resolver(),
            rooms,
            beds,
            accounts,
            bills,
            handovers,
            attempts,
            current,
            telemetry,
            pricing,
            new ObjectMapper(),
            config,
            codes,
            qr,
            attachments,
            directory,
            notifier,
            calculator,
            scheduleService,
            suspension,
            assembler,
            checkIns);

    room = new Room();
    room.setId("room");
    room.setCode("A101");
    account = new RoomUtilityAccount();
    account.setRoom(EntityReferenceFixtures.reference(Room.class, "room"));
    account.setRepresentative(EntityReferenceFixtures.reference(Student.class, "s1"));
    account.setLastClosedAt(Instant.parse("2026-01-01T00:00:00Z"));
    actor = new User();
    actor.setId("s1");
    actor.setRole(UserRole.STUDENT);
    lenient().when(rooms.findUtilityLockedById("room")).thenReturn(Optional.of(room));
    lenient().when(accounts.findById("room")).thenReturn(Optional.of(account));
    lenient().when(current.getCurrentUserId()).thenAnswer(i -> actor.getId());
    lenient().when(current.requireCurrentUser()).thenReturn(actor);
    lenient()
        .doAnswer(
            i -> {
              if (actor.getRole() == UserRole.STUDENT)
                throw new fit.se.smartdormitorymanagementsystemserver.exception.ApiException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "staff only");
              return null;
            })
        .when(current)
        .requireStaff();
    lenient()
        .doAnswer(
            i -> {
              if (actor.getRole() != UserRole.STUDENT)
                throw new fit.se.smartdormitorymanagementsystemserver.exception.ApiException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "student only");
              return null;
            })
        .when(current)
        .requireStudent();
    lenient()
        .when(beds.findByRoom_IdOrderByCodeAsc("room"))
        .thenReturn(List.of(bed("s1"), bed("s2")));
  }

  /** Đăng nhập bằng tài khoản BQL. */
  void loginStaff() {
    actor.setId("staff");
    actor.setRole(UserRole.ADMIN);
  }

  /** Đăng nhập bằng sinh viên {@code id}. */
  void loginStudent(String id) {
    actor.setId(id);
    actor.setRole(UserRole.STUDENT);
  }

  Bed bed(String id) {
    var b = new Bed();
    b.setStudent(EntityReferenceFixtures.reference(Student.class, id));
    b.setStatus(BedStatus.OCCUPIED);
    return b;
  }

  /** Hóa đơn chưa đóng, hạn sau 1 giờ (chưa có mốc xử lý, giống hóa đơn cũ). */
  RoomUtilityBill bill() {
    var b = new RoomUtilityBill();
    b.setId("bill");
    b.setRoom(EntityReferenceFixtures.reference(Room.class, "room"));
    b.setRoomCode("A101");
    b.setMemberIds("s1,s2");
    b.setRepresentative(EntityReferenceFixtures.reference(Student.class, "s1"));
    b.setStatus(RoomUtilityBill.STATUS_PENDING);
    b.setPeriodFrom(Instant.parse("2026-01-01T00:00:00Z"));
    b.setPeriodTo(Instant.parse("2026-02-01T00:00:00Z"));
    b.setIssuedAt(Instant.now().minusSeconds(10000));
    b.setDueAt(Instant.now().plusSeconds(3600));
    b.setAmount(BigDecimal.valueOf(250000));
    return b;
  }

  /**
   * Hóa đơn có hạn cách {@link #NOW} một khoảng {@code untilDue} và đủ các mốc theo cấu hình mặc
   * định (nhắc trước 72 giờ, ân hạn 5 ngày, cảnh báo cuối trước 48 giờ, kỷ luật 30 ngày, nhắc hằng
   * ngày lúc 8 giờ). Repository trả về hóa đơn này cho id "bill".
   */
  RoomUtilityBill dueIn(Duration untilDue) {
    return withMilestones(NOW.plus(untilDue), RoomUtilityPolicy.DEFAULT);
  }

  RoomUtilityBill withMilestones(Instant dueAt, RoomUtilityPolicy policy) {
    var b = bill();
    b.setIssuedAt(dueAt.minus(Duration.ofDays(10)));
    b.setDueAt(dueAt);
    calculator.apply(b, policy, null);
    b.setServiceState(RoomServiceState.NORMAL);
    lenient().when(bills.findLockedById("bill")).thenReturn(Optional.of(b));
    lenient().when(bills.findById("bill")).thenReturn(Optional.of(b));
    lenient().when(bills.findByRoom_IdOrderByPeriodToDesc("room")).thenReturn(List.of(b));
    return b;
  }

  /** Báo cáo của {@code reporter} về {@code accused} cho hóa đơn "bill". */
  RoomUtilityReport report(String reporter, String accused, UtilityReportStatus status) {
    var r = new RoomUtilityReport();
    r.setId("report-" + reporter);
    r.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "bill"));
    r.setRoom(EntityReferenceFixtures.reference(Room.class, "room"));
    r.setReporter(EntityReferenceFixtures.reference(Student.class, reporter));
    r.setRepresentative(EntityReferenceFixtures.reference(Student.class, "s1"));
    r.setAccusedStudent(EntityReferenceFixtures.reference(Student.class, accused));
    r.setType(
        "s1".equals(accused)
            ? UtilityReportType.REPRESENTATIVE_COLLECTED
            : UtilityReportType.MEMBER_NOT_CONTRIBUTED);
    r.setStatus(status);
    r.setContent("Nội dung báo cáo đủ dài để hợp lệ");
    r.setCreatedAt(NOW);
    return r;
  }

  /** ID các thông báo đã ghi vào outbox, theo thứ tự. */
  List<String> sentEvents() {
    var capture = ArgumentCaptor.forClass(RoomUtilityNotification.class);
    verify(outbox, atLeast(0)).save(capture.capture());
    return capture.getAllValues().stream().map(RoomUtilityNotification::getId).toList();
  }

  /** Thông báo đã ghi có ID kết thúc bằng {@code suffix}. */
  RoomUtilityNotification sent(String suffix) {
    var capture = ArgumentCaptor.forClass(RoomUtilityNotification.class);
    verify(outbox, atLeast(0)).save(capture.capture());
    return capture.getAllValues().stream()
        .filter(n -> n.getId().endsWith(suffix))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Không có thông báo " + suffix));
  }

  /** Các lỗi vi phạm đã lưu. */
  List<RoomUtilityViolation> savedViolations() {
    var capture = ArgumentCaptor.forClass(RoomUtilityViolation.class);
    verify(violations, atLeast(0)).save(capture.capture());
    return capture.getAllValues();
  }

  /** Giờ Việt Nam → Instant. */
  static Instant vn(String localDateTime) {
    return LocalDateTime.parse(localDateTime).atZone(BillMilestoneCalculator.ZONE).toInstant();
  }
}
