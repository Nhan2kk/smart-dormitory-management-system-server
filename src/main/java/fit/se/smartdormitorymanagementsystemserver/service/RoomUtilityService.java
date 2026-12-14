package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RoomUtilityPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityAccountEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityHandover;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.payment.PaymentCodeGenerator;
import fit.se.smartdormitorymanagementsystemserver.service.payment.RegistrationPaymentPublisher;
import fit.se.smartdormitorymanagementsystemserver.service.payment.VietQrUrlBuilder;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.*;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Điện nước theo phòng: người đại diện (trưởng phòng), chốt và phát hành hóa đơn, thanh toán (QR,
 * tiền mặt), tìm kiếm, ràng buộc khi chuyển/trả phòng.
 *
 * <p>Nhắc trước hạn và chuyển quá hạn nằm ở RoomUtilityReminderService; báo cáo giữa các thành viên ở
 * RoomUtilityReportService (package service.roomutility).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityService {
  private final EntityReferenceResolver references;
  public static final ZoneId ZONE = BillMilestoneCalculator.ZONE;
  private final RoomRepository rooms;
  private final BedRepository beds;
  private final RoomUtilityAccountRepository accounts;
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityHandoverRepository handovers;
  private final RoomUtilityPaymentAttemptRepository attempts;
  private final CurrentUserService current;
  private final UtilityTelemetryClient telemetry;
  private final UtilityTariffService pricing;
  private final ObjectMapper mapper;
  private final SepayProperties sepay;
  private final PaymentCodeGenerator codes;
  private final VietQrUrlBuilder qr;
  private final AttachmentService attachments;
  private final RoomUtilityDirectory directory;
  private final RoomUtilityNotifier notifier;
  private final RegistrationPaymentPublisher paymentPublisher;
  private final BillMilestoneCalculator calculator;
  private final RoomUtilityScheduleService schedules;
  private final RoomUtilityBillAssembler assembler;
  private final CheckInRecordRepository checkIns;
  private final RoomUtilityRealtimePublisher realtime;
  private final DormSettlementService dormSettlement;
  private final StayTermFilterService stayTermFilter;

  /**
   * Báo realtime cho phòng rằng trưởng phòng/đề nghị bàn giao vừa đổi (gửi sau commit), kèm tài khoản
   * điện nước mới để client cập nhật thẳng mà không gọi lại /detail.
   */
  private void publishAccount(
      Room room, RoomUtilityAccount a, String action, String... extraRecipients) {
    realtime.publish(
        new RoomUtilityAccountEvent(
            a.roomId(),
            action,
            a.representativeId(),
            a.proposedRepresentativeId(),
            accountDto(room, a)),
        Arrays.asList(extraRecipients));
  }

  /** Lỗi 409 với nội dung cho trước. */
  private ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }

  /** Phòng theo id, khóa ghi cho nghiệp vụ điện nước; không thấy thì 404. */
  private Room lock(String id) {
    return rooms
        .findUtilityLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
  }

  /** Tài khoản điện nước của phòng; chưa có thì tạo và lưu. */
  private RoomUtilityAccount account(String id) {
    return accounts
        .findById(id)
        .orElseGet(
            () -> {
              var a = new RoomUtilityAccount();
              a.setRoom(references.room(id));
              return accounts.save(a);
            });
  }

  /** Tài khoản điện nước của phòng; chưa có thì trả bản tạm (không lưu). */
  private RoomUtilityAccount lookupAccount(String id) {
    return accounts
        .findById(id)
        .orElseGet(
            () -> {
              var a = new RoomUtilityAccount();
              a.setRoom(references.room(id));
              return a;
            });
  }

  /** Id sinh viên đang ở phòng. */
  private List<String> members(String id) {
    return directory.members(id);
  }

  /** Tên sinh viên theo id. */
  private String name(String id) {
    return directory.name(id);
  }

  /** Báo lỗi 403 nếu sinh viên không ở phòng. */
  private void member(String roomId, String studentId) {
    if (!members(roomId).contains(studentId))
      throw new ApiException(HttpStatus.FORBIDDEN, "Sinh viên không đang ở phòng này");
  }

  /** Sinh viên chỉ xem phòng mình ở; còn lại phải là nhân viên. */
  private void view(String roomId) {
    if (current.requireCurrentUser().getRole() == UserRole.STUDENT)
      member(roomId, current.getCurrentUserId());
    else current.requireStaff();
  }

  /** Hóa đơn điện nước theo id, khóa ghi; không thấy thì 404. */
  private RoomUtilityBill lockedBill(String id) {
    return bills
        .findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
  }

  /** Tài khoản điện nước trả về: đại diện, người được đề nghị, thành viên, mốc chốt, công nợ. */
  private Account accountDto(Room room, RoomUtilityAccount a) {
    return new Account(
        room.getId(),
        room.getCode(),
        a.representativeId(),
        name(a.representativeId()),
        a.proposedRepresentativeId(),
        members(room.getId()).stream().map(id -> new Member(id, name(id))).toList(),
        a.getLastClosedAt(),
        a.getDebtConfirmedAt(),
        a.getDebtResolution());
  }

  // ── Người đại diện ─────────────────────────────────────────────────────────────────

  /** Tài khoản điện nước của phòng sinh viên đang ở; không ở phòng nào thì null. */
  public Account mine() {
    current.requireStudent();
    return beds.findByStudent_IdAndStatus(current.getCurrentUserId(), BedStatus.OCCUPIED).stream()
        .findFirst()
        .map(b -> detail(b.getRoom().getId()))
        .orElse(null);
  }

  /** Trạng thái hóa đơn và lượt thanh toán gần nhất của người dùng. */
  public PaymentStatus paymentStatus(String id) {
    var b =
        bills
            .findById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    String actor = current.getCurrentUserId();
    if (current.requireCurrentUser().getRole() == UserRole.STUDENT
        && !members(b.roomId()).contains(actor)
        && !directory.billMembers(b).contains(actor))
      throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không thuộc hóa đơn phòng này");
    var a =
        attempts.findByBill_IdOrderByCreatedAtDesc(id).stream()
            .filter(p -> p.studentId().equals(actor))
            .findFirst()
            .orElse(null);
    return new PaymentStatus(
        b.getStatus(),
        a == null ? null : a.getStatus(),
        a == null ? null : a.getExpiresAt(),
        Instant.now());
  }

  /** Tài khoản điện nước của phòng. */
  public Account detail(String roomId) {
    view(roomId);
    var room = lock(roomId);
    return accountDto(room, account(roomId));
  }

  /** Tài khoản điện nước của mọi phòng cho nhân viên. */
  public List<Account> roomAccounts() {
    current.requireStaff();
    return rooms.findAll().stream().map(r -> accountDto(r, lookupAccount(r.getId()))).toList();
  }

  /** Lịch sử bàn giao đại diện của phòng, mới nhất trước. */
  public List<Handover> history(String roomId) {
    view(roomId);
    return handovers.findByRoom_IdOrderByCreatedAtDesc(roomId).stream()
        .map(
            h ->
                new Handover(
                    h.getId(),
                    h.previousRepresentativeId(),
                    h.representativeId(),
                    h.getRepresentative().getFullName(),
                    h.actorId(),
                    h.getActor().getFullName(),
                    h.getAction(),
                    h.getCreatedAt()))
        .toList();
  }

  /** Ghi một dòng lịch sử bàn giao đại diện. */
  private void history(RoomUtilityAccount a, String previous, String action) {
    var h = new RoomUtilityHandover();
    h.setId(UUID.randomUUID().toString());
    h.setRoom(references.room(a.roomId()));
    h.setPreviousRepresentative(references.student(previous));
    h.setRepresentative(references.student(a.representativeId()));
    h.setActor(references.user(current.getCurrentUserId()));
    h.setAction(action);
    h.setCreatedAt(Instant.now());
    handovers.save(h);
    notifier.audit(action, a.roomId(), Map.of("representativeId", a.representativeId()));
  }

  /** BQL chỉ định đại diện phòng (phải đang ở phòng). */
  public Account assign(Assignment req) {
    current.requireStaff();
    var room = lock(req.roomId());
    member(req.roomId(), req.studentId());
    var a = account(req.roomId());
    if (Objects.equals(a.representativeId(), req.studentId())) return accountDto(room, a);
    if (req.confirmReplacement()
        && !Objects.equals(a.representativeId(), req.expectedRepresentativeId()))
      throw conflict("Người đại diện đã thay đổi. Vui lòng tải lại danh sách và xác nhận lại");
    if (a.representativeId() != null && !req.confirmReplacement())
      throw conflict("Phòng đã có người đại diện. Cần xác nhận trước khi thay đổi");
    String old = a.representativeId();
    a.setRepresentative(references.student(req.studentId()));
    a.setProposedRepresentative(null);
    a.setProposedBy(null);
    invalidateDebt(a);
    history(a, old, "APPOINTED");
    notifier.notifyRoom(
        req.roomId(),
        "REPRESENTATIVE:" + UUID.randomUUID(),
        "Người đại diện điện nước",
        "BQL chỉ định " + name(req.studentId()) + " làm trưởng phòng, đại diện thanh toán điện nước.");
    publishAccount(room, a, "APPOINTED", old);
    return accountDto(room, a);
  }

  /** Đại diện hiện tại đề nghị bàn giao cho thành viên khác. */
  public Account propose(Assignment req) {
    var room = lock(req.roomId());
    var a = account(req.roomId());
    String actor = current.getCurrentUserId();
    if (!actor.equals(a.representativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ người đại diện hiện tại được đề nghị bàn giao");
    member(req.roomId(), actor);
    member(req.roomId(), req.studentId());
    if (actor.equals(req.studentId())) throw conflict("Chọn thành viên khác trong phòng");
    a.setProposedRepresentative(references.student(req.studentId()));
    a.setProposedBy(references.user(actor));
    // Chỉ người được đề nghị nhận thông báo; các màn hình đang mở của cả phòng cập nhật realtime.
    notifier.notifyStudentsNow(
        "PROPOSED:" + UUID.randomUUID(),
        List.of(req.studentId()),
        "Đề nghị nhận vai trò trưởng phòng",
        name(actor)
            + " đề nghị bạn làm trưởng phòng (đại diện thanh toán điện nước). Mở trang Điện nước để"
            + " chấp nhận hoặc từ chối.");
    publishAccount(room, a, "PROPOSED");
    return accountDto(room, a);
  }

  /** Người được đề nghị chấp nhận hoặc từ chối nhận vai trò đại diện. */
  public Account respond(String roomId, boolean accept) {
    var room = lock(roomId);
    var a = account(roomId);
    String actor = current.getCurrentUserId();
    if (!actor.equals(a.proposedRepresentativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Bạn không phải người được đề nghị nhận bàn giao");
    member(roomId, actor);
    member(roomId, a.representativeId());
    String old = a.representativeId();
    String proposer = a.proposedById() == null ? old : a.proposedById();
    if (accept) {
      a.setRepresentative(references.student(actor));
      invalidateDebt(a);
      history(a, old, "ACCEPTED");
    }
    a.setProposedRepresentative(null);
    a.setProposedBy(null);
    String event = UUID.randomUUID().toString();
    if (accept) {
      // Người đề nghị biết đề nghị đã được chấp nhận; các thành viên còn lại biết trưởng phòng mới.
      notifier.notifyStudentsNow(
          "HANDOVER_ACCEPTED:" + event,
          List.of(proposer),
          "Đề nghị bàn giao đã được chấp nhận",
          name(actor)
              + " đã chấp nhận làm trưởng phòng. Bạn không còn là đại diện thanh toán điện nước.");
      var others =
          members(roomId).stream().filter(id -> !id.equals(actor) && !id.equals(proposer)).toList();
      notifier.notifyStudentsNow(
          "REPRESENTATIVE:" + event,
          others,
          "Phòng có trưởng phòng mới",
          name(actor) + " đã được chọn làm trưởng phòng, đại diện thanh toán điện nước của phòng.");
    } else {
      notifier.notifyStudentsNow(
          "HANDOVER_REJECTED:" + event,
          List.of(proposer),
          "Đề nghị bàn giao bị từ chối",
          name(actor) + " đã từ chối làm trưởng phòng. Bạn vẫn là đại diện thanh toán điện nước.");
    }
    publishAccount(room, a, accept ? "ACCEPTED" : "REJECTED", proposer);
    return accountDto(room, a);
  }

  /** Xóa xác nhận xử lý công nợ. */
  private void invalidateDebt(RoomUtilityAccount a) {
    a.setDebtConfirmedAt(null);
    a.setDebtConfirmedBy(null);
    a.setDebtResolution(null);
  }

  /** BQL xác nhận cách xử lý công nợ và người tiếp tục phụ trách. */
  public Account confirmDebt(Confirmation req) {
    current.requireStaff();
    var room = lock(req.roomId());
    var a = account(req.roomId());
    member(req.roomId(), a.representativeId());
    if (req.note().trim().length() < 10)
      throw conflict("Ghi rõ cách xử lý công nợ (ít nhất 10 ký tự)");
    a.setDebtConfirmedAt(Instant.now());
    a.setDebtConfirmedBy(references.user(current.getCurrentUserId()));
    a.setDebtResolution(req.note().trim());
    history(a, a.representativeId(), "DEBT_RESPONSIBILITY_CONFIRMED");
    return accountDto(room, a);
  }

  /** Khởi tạo mốc chốt đầu tiên của phòng (tròn giờ, không ở tương lai). */
  public Account initialize(Initialize req) {
    current.requireStaff();
    var room = lock(req.roomId());
    var a = account(req.roomId());
    if (a.getLastClosedAt() != null) throw conflict("Phòng đã có mốc chốt, không thể khởi tạo lại");
    validateHour(req.from());
    if (req.from().isAfter(Instant.now())) throw conflict("Mốc bắt đầu không được ở tương lai");
    a.setLastClosedAt(req.from());
    notifier.audit(
        "INITIALIZE_ROOM_UTILITY_START", room.getId(), Map.of("roomCode", room.getCode(), "from", req.from()));
    return accountDto(room, a);
  }

  /**
   * Khởi tạo mốc đầu kỳ cho nhiều phòng một lần (BQL đã xem gợi ý ở màn trạng thái và xác nhận). Tất
   * cả cùng một transaction: một phòng lỗi thì không phòng nào được ghi, tránh khởi tạo dở dang.
   */
  public List<Account> initializeMany(List<Initialize> requests) {
    current.requireStaff();
    if (requests == null || requests.isEmpty()) throw conflict("Chọn ít nhất một phòng để khởi tạo");
    return requests.stream().map(this::initialize).toList();
  }

  /**
   * Mốc đầu kỳ khi sinh viên hoàn tất nhận phòng (làm tròn xuống giờ chẵn vì công tơ chốt theo giờ).
   *
   * <ul>
   *   <li>Phòng chưa có mốc: lấy giờ nhận phòng làm mốc đầu kỳ.
   *   <li>Phòng đã có mốc nhưng không còn ai khác đã nhận phòng (phòng trống rồi có người mới vào):
   *       dời mốc tới giờ nhận phòng để khoảng phòng trống không bị tính vào hóa đơn của người mới.
   *   <li>Phòng đang có người khác ở: giữ mốc, người mới vào chung kỳ đang chạy.
   * </ul>
   */
  public void startOnCheckIn(String roomId, String studentId, Instant checkedInAt) {
    var room = lock(roomId);
    var a = account(roomId);
    Instant start = checkedInAt.truncatedTo(ChronoUnit.HOURS);
    boolean othersCheckedIn =
        checkedInMembers(roomId).stream().anyMatch(record -> !record.studentId().equals(studentId));
    // Người nhận phòng đầu tiên của phòng trống mặc định làm trưởng phòng (đại diện điện nước).
    boolean appointed = !othersCheckedIn && a.representativeId() == null;
    if (appointed) {
      a.setRepresentative(references.student(studentId));
      a.setProposedRepresentative(null);
      a.setProposedBy(null);
      history(a, null, "CHECK_IN");
      notifier.notifyRoom(
          roomId,
          "REPRESENTATIVE:" + UUID.randomUUID(),
          "Người đại diện điện nước",
          name(studentId)
              + " là người nhận phòng đầu tiên nên được chọn làm trưởng phòng, đại diện thanh toán"
              + " điện nước.");
    }
    Instant previous = a.getLastClosedAt();
    if (previous == null || (!othersCheckedIn && previous.isBefore(start))) {
      a.setLastClosedAt(start);
      notifier.audit(
          "START_ROOM_UTILITY_PERIOD_ON_CHECK_IN",
          room.getId(),
          Map.of("roomCode", room.getCode(), "studentId", studentId, "from", start));
    }
    // Gửi sau khi đã dời mốc đầu kỳ để tài khoản kèm theo sự kiện là bản cuối cùng.
    if (appointed) publishAccount(room, a, "CHECK_IN");
  }

  /** Biên bản nhận phòng đã hoàn tất của các sinh viên đang ở phòng (giường OCCUPIED). */
  private List<CheckInRecord> checkedInMembers(String roomId) {
    var residents = new HashSet<>(members(roomId));
    return checkIns.findByBed_Room_IdAndStatus(roomId, CheckInStatus.COMPLETED).stream()
        .filter(record -> residents.contains(record.studentId()) && record.getActualCheckInDate() != null)
        .toList();
  }

  /** Gợi ý mốc đầu kỳ: giờ nhận phòng sớm nhất của sinh viên đang ở phòng (làm tròn xuống giờ). */
  private Instant suggestedStart(String roomId) {
    return checkedInMembers(roomId).stream()
        .map(record -> record.getActualCheckInDate().toInstant())
        .min(Comparator.naturalOrder())
        .map(at -> at.truncatedTo(ChronoUnit.HOURS))
        .orElse(null);
  }

  /**
   * Trạng thái chốt của từng phòng cho BQL: phòng nào sẽ chốt được ở kỳ tới, phòng nào còn thiếu điều
   * kiện gì (theo thứ tự cần xử lý), kèm mốc đầu kỳ gợi ý cho phòng chưa có mốc. Không gọi IoT nên
   * không kiểm tra được số đo; thiếu số đo chỉ được phát hiện lúc chốt và báo cho BQL khi đó.
   */
  @Transactional(readOnly = true)
  public List<ClosingStatus> closingStatuses() {
    current.requireStaff();
    var now = Instant.now();
    var active = schedules.activeAt(now).orElse(null);
    return rooms.findAll().stream()
        .sorted(Comparator.comparing(Room::getCode))
        .map(room -> closingStatus(room, lookupAccount(room.getId()), active, now))
        .toList();
  }

  /** Tình trạng chốt của một phòng: mốc gần nhất, mốc kế tiếp, thành viên và vấn đề cản trở. */
  private ClosingStatus closingStatus(
      Room room, RoomUtilityAccount a, RoomUtilitySchedule active, Instant now) {
    var memberIds = members(room.getId());
    var checkedIn = checkedInMembers(room.getId());
    Instant start = a.getLastClosedAt();
    Instant next = start == null ? null : schedules.upcomingCutoff(start).orElse(null);
    RoomClosingIssue issue;
    String detail = null;
    if (memberIds.isEmpty()) issue = RoomClosingIssue.NO_MEMBERS;
    else if (start == null && checkedIn.isEmpty()) issue = RoomClosingIssue.NOT_CHECKED_IN;
    else if (start == null) issue = RoomClosingIssue.NO_START;
    else if (active == null) issue = RoomClosingIssue.NO_SCHEDULE;
    else if (a.representativeId() == null) issue = RoomClosingIssue.NO_REPRESENTATIVE;
    else {
      LocalDate first = start.atZone(ZONE).toLocalDate();
      boolean electric = pricing.tariffForPeriod("ELECTRICITY", first) != null;
      boolean water = pricing.tariffForPeriod("WATER", first) != null;
      issue =
          !electric && !water
              ? RoomClosingIssue.MISSING_TARIFF
              : !electric
                  ? RoomClosingIssue.MISSING_ELECTRICITY_TARIFF
                  : !water
                      ? RoomClosingIssue.MISSING_WATER_TARIFF
                      : active.isAutomaticIssue() ? RoomClosingIssue.READY : RoomClosingIssue.AUTO_ISSUE_OFF;
      if (!electric || !water) detail = RoomUtilityNotifier.DAY.format(start);
    }
    return new ClosingStatus(
        room.getId(),
        room.getCode(),
        memberIds.size(),
        checkedIn.size(),
        a.representativeId(),
        name(a.representativeId()),
        start,
        start == null ? suggestedStart(room.getId()) : null,
        next,
        issue.code(),
        detail == null ? issue.message() : issue.message(detail));
  }

  // ── Chốt và phát hành hóa đơn ──────────────────────────────────────────────────────

  /** Mốc chốt phải tròn giờ. */
  private void validateHour(Instant t) {
    if (t == null || t.getNano() != 0 || t.getEpochSecond() % 3600 != 0)
      throw conflict("Mốc chốt phải tròn giờ theo dữ liệu công tơ");
  }

  /** Xem trước hóa đơn điện nước đến mốc cho trước. */
  public Preview preview(Issue req) {
    current.requireStaff();
    var room = lock(req.roomId());
    return calculate(room, account(req.roomId()), req.to(), req.finalSettlement());
  }

  /** Tính tiêu thụ và tiền điện nước từ mốc chốt trước đến mốc mới theo dữ liệu IoT và biểu giá. */
  private Preview calculate(Room room, RoomUtilityAccount a, Instant to, boolean finalSettlement) {
    validateHour(to);
    if (a.getLastClosedAt() == null) throw RoomClosingIssue.NO_START.exception();
    if (finalSettlement && to.equals(a.getLastClosedAt()) && !to.isAfter(Instant.now())) {
      if (members(room.getId()).size() != 1)
        throw conflict("Chỉ quyết toán cuối phòng khi còn một thành viên");
      member(room.getId(), a.representativeId());
      if (bills.findByRoom_IdOrderByPeriodToDesc(room.getId()).stream()
          .anyMatch(RoomUtilityBill::isUnpaid))
        throw conflict("Thành viên cuối phải thanh toán hết điện nước trước khi rời phòng");
      return new Preview(
          accountDto(room, a),
          to,
          to,
          Instant.now(),
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          List.of(),
          "{}");
    }
    if (!to.isAfter(a.getLastClosedAt()) || to.isAfter(Instant.now()))
      throw conflict("Mốc chốt phải sau mốc đã chốt và không ở tương lai");
    if (a.representativeId() == null) throw RoomClosingIssue.NO_REPRESENTATIVE.exception();
    member(room.getId(), a.representativeId());
    var schedule = schedules.activeAt(to).orElseThrow(RoomClosingIssue.NO_SCHEDULE::exception);
    var from = a.getLastClosedAt();
    var data =
        mapper.readTree(
            telemetry.post(
                "rooms/interval-usage",
                Map.of("roomCode", room.getCode(), "from", from.toString(), "to", to.toString())));
    if (!data.path("complete").asBoolean(false)) throw RoomClosingIssue.MISSING_READINGS.exception();
    BigDecimal electric = new BigDecimal(data.path("electricityKwh").asText());
    BigDecimal water = new BigDecimal(data.path("waterM3").asText());
    // Cả kỳ tính theo giá có hiệu lực ngày bắt đầu kỳ; giá đổi trong kỳ áp dụng từ kỳ sau.
    LocalDate first = from.atZone(ZONE).toLocalDate();
    var et = pricing.tariffForPeriod("ELECTRICITY", first);
    var wt = pricing.tariffForPeriod("WATER", first);
    if (et == null || wt == null) {
      var issue =
          et == null && wt == null
              ? RoomClosingIssue.MISSING_TARIFF
              : et == null ? RoomClosingIssue.MISSING_ELECTRICITY_TARIFF : RoomClosingIssue.MISSING_WATER_TARIFF;
      throw issue.exception(RoomUtilityNotifier.DAY.format(from));
    }
    var e = pricing.calculate(et, electric);
    var w = pricing.calculate(wt, water);
    // Hạn thanh toán theo ngày thanh toán của cấu hình; chốt thủ công trễ cũng không lùi hạn.
    Instant due = calculator.dueAt(RoomUtilityPolicy.of(schedule), to);
    return new Preview(
        accountDto(room, a),
        from,
        to,
        due,
        electric,
        water,
        e.estimatedCost().add(w.estimatedCost()),
        List.of(
            new Charge(RoomUtilityChargeReader.ELECTRICITY, "kWh", electric, e.estimatedCost(), lines(e)),
            new Charge(RoomUtilityChargeReader.WATER, "m³", water, w.estimatedCost(), lines(w))),
        mapper.writeValueAsString(Map.of("electricity", e, "water", w, "telemetry", data)));
  }

  /** Tiền từng bậc giá của một kết quả tính. */
  private static List<ChargeLine> lines(TariffDtos.Calculation c) {
    return c.lines() == null
        ? List.of()
        : c.lines().stream()
            .map(l -> new ChargeLine(l.from(), l.to(), l.quantity(), l.unitPrice(), l.amount()))
            .toList();
  }

  /** Nhân viên chốt và phát hành hóa đơn điện nước. */
  public Bill issue(Issue req) {
    current.requireStaff();
    return issueInternal(req);
  }

  /** Chốt và phát hành hóa đơn điện nước (không kiểm tra quyền; dùng nội bộ và lịch tự động). */
  public Bill issueInternal(Issue req) {
    var room = lock(req.roomId());
    var a = account(req.roomId());
    var previous =
        bills.findByRoom_IdOrderByPeriodToDesc(req.roomId()).stream()
            .filter(
                b ->
                    b.getPeriodTo().equals(req.to())
                        && b.isFinalSettlement() == req.finalSettlement())
            .findFirst();
    if (previous.isPresent()
        && a.getLastClosedAt() != null
        && !req.to().isAfter(a.getLastClosedAt())) return assembler.toDto(previous.get());
    if (req.finalSettlement() && members(req.roomId()).size() != 1)
      throw conflict("Chỉ quyết toán cuối phòng khi còn một thành viên");
    var p = calculate(room, a, req.to(), req.finalSettlement());
    var bill = new RoomUtilityBill();
    bill.setFinalSettlement(req.finalSettlement());
    bill.setId(UUID.randomUUID().toString());
    bill.setRoom(room);
    bill.setRoomCode(room.getCode());
    bill.setPeriodFrom(p.from());
    bill.setPeriodTo(p.to());
    bill.setIssuedAt(Instant.now());
    bill.setRepresentative(references.student(a.representativeId()));
    bill.setMemberIds(String.join(",", members(room.getId())));
    bill.setElectricityKwh(p.electricityKwh());
    bill.setWaterM3(p.waterM3());
    bill.setAmount(p.amount());
    bill.setPricingSnapshot(p.pricingSnapshot());
    bill.setStatus(
        p.amount().signum() == 0 ? RoomUtilityBill.STATUS_PAID : RoomUtilityBill.STATUS_PENDING);
    // Chụp các mốc xử lý theo cấu hình có hiệu lực lúc chốt; đổi cấu hình sau này không ảnh hưởng.
    var schedule = schedules.activeAt(req.to()).orElse(null);
    calculator.apply(
        bill,
        RoomUtilityPolicy.of(schedule),
        schedule == null ? RoomUtilityPolicy.DEFAULT_SCHEDULE_ID : schedule.getId());
    if (p.amount().signum() == 0) {
      bill.setPaidAt(bill.getIssuedAt());
      bill.setPaymentMethod("ZERO");
    }
    bill.refreshStage();
    bills.save(bill);
    a.setLastClosedAt(req.to());
    invalidateDebt(a);
    notifier.audit(
        "ISSUE_ROOM_UTILITY_BILL",
        bill.getId(),
        Map.of("amount", bill.getAmount(), "from", bill.getPeriodFrom(), "to", bill.getPeriodTo()));
    if (bill.getAmount().signum() == 0)
      notifier.notifyBill(bill, "PAID", "Phòng đã thanh toán điện nước", null, false);
    else
      notifier.notifyBill(
          bill,
          "ISSUED",
          "Đã đến kỳ đóng tiền điện nước",
          "Hóa đơn kỳ này đã được phát hành. Mỗi người góp khoảng "
              + RoomUtilityNotifier.money(
                  RoomUtilityBillAssembler.share(
                      bill.getAmount(), directory.billMembers(bill).size()))
              + " (tham khảo). Hạn thanh toán "
              + RoomUtilityNotifier.TIME.format(bill.getDueAt())
              + ".",
          true);
    return assembler.toDto(bill);
  }

  /** Cảnh báo chốt thất bại: chỉ gửi BQL (không gửi sinh viên), mỗi phòng tối đa một lần mỗi ngày. */
  public void issueFailed(String roomId, String message) {
    var room = lock(roomId);
    notifier.enqueue(
        "ROOM_UTILITY:CLOSE_FAILED:" + roomId + ":" + LocalDate.now(ZONE),
        directory.staffIds(),
        "Phòng chưa thể chốt điện nước",
        "Phòng " + room.getCode() + ": " + message,
        RoomUtilityNotifier.STAFF_PATH,
        null,
        false);
  }

  /**
   * Tự động chốt kỳ tới lịch. Mốc chốt kế tiếp được xác định theo từng phiên bản cấu hình (xem
   * RoomUtilityScheduleService#nextCutoff); mỗi lần chỉ chốt một kỳ, các kỳ bị lỡ được chốt lần lượt ở
   * các lượt quét sau, không gộp nhiều kỳ.
   */
  public void automaticIssue(String roomId) {
    lock(roomId);
    var a = account(roomId);
    if (members(roomId).isEmpty()) return;
    var now = Instant.now();
    var s = schedules.activeAt(now).orElse(null);
    if (s == null || !s.isAutomaticIssue()) return;
    if (a.getLastClosedAt() == null) {
      // Chưa ai nhận phòng thì chưa có gì để tính. Đã có người ở mà thiếu mốc thì báo BQL trong ngày
      // chốt của tháng này (bộ quét bắt lỗi và gửi cảnh báo, mỗi phòng một lần mỗi ngày).
      Instant cutoff =
          BillMilestoneCalculator.closeAt(YearMonth.now(ZONE), s.getCloseDay());
      boolean closingDay = !now.isBefore(cutoff) && now.isBefore(cutoff.plus(Duration.ofDays(1)));
      if (closingDay && !checkedInMembers(roomId).isEmpty()) throw RoomClosingIssue.NO_START.exception();
      return;
    }
    schedules
        .nextCutoff(a.getLastClosedAt(), now)
        .ifPresent(cutoff -> issueInternal(new Issue(roomId, cutoff, false)));
  }

  // ── Tìm kiếm và thanh toán ─────────────────────────────────────────────────────────

  /** Một hóa đơn theo ID (BQL hoặc thành viên của kỳ/phòng). */
  public Bill bill(String id) {
    var b =
        bills
            .findById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    if (current.requireCurrentUser().getRole() == UserRole.STUDENT) {
      String actor = current.getCurrentUserId();
      if (!directory.billMembers(b).contains(actor) && !members(b.roomId()).contains(actor))
        throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không thuộc hóa đơn phòng này");
    } else current.requireStaff();
    return assembler.toDto(b);
  }

  /**
   * Một trang hóa đơn điện nước cho BQL: lọc và phân trang trong cơ sở dữ liệu, dựng DTO theo lô cho cả trang.
   */
  @Transactional(readOnly = true)
  public PageResponse<Bill> searchPage(ManagementSearch req) {
    current.requireStaff();
    var query = new RoomUtilityBillQuery(req, stayTermFilter.window(req.stayTermId()), Instant.now());
    var pageable = query.pageable();
    var page = bills.findAll(query.specification(), pageable);
    return PageResponse.from(
        new PageImpl<>(assembler.toDtos(page.getContent()), pageable, page.getTotalElements()));
  }

  /** Hóa đơn điện nước theo phòng/bộ lọc; sinh viên chỉ thấy hóa đơn mình thuộc. */
  public List<Bill> search(Search req) {
    boolean student = current.requireCurrentUser().getRole() == UserRole.STUDENT;
    String actor = current.getCurrentUserId();
    var list =
        req.roomId() == null
            ? bills.findAll()
            : bills.findByRoom_IdOrderByPeriodToDesc(req.roomId());
    var now = Instant.now();
    var dtos =
        list.stream()
            .filter(
                b ->
                    !student
                        || directory.billMembers(b).contains(actor)
                        || members(b.roomId()).contains(actor))
            .filter(b -> !req.debtOnly() || (b.isUnpaid() && b.getDueAt().isBefore(now)))
            .filter(
                b ->
                    req.stages() == null
                        || req.stages().isEmpty()
                        || req.stages().contains(b.computeStage()))
            .sorted(Comparator.comparing(RoomUtilityBill::getPeriodTo).reversed())
            .map(assembler::toDto);
    if (Boolean.TRUE.equals(req.pendingReportsOnly()))
      dtos = dtos.filter(b -> b.pendingReportCount() > 0);
    return dtos.toList();
  }

  /** Tạo hoặc dùng lại mã QR thanh toán phần của sinh viên trong hóa đơn. */
  public BillPaymentQrResponse payment(String id) {
    current.requireStudent();
    var b = lockedBill(id);
    lock(b.roomId());
    String actor = current.getCurrentUserId();
    member(b.roomId(), actor);
    if (!b.isUnpaid()) throw conflict("Hóa đơn đã thanh toán");
    if (!sepay.isEnabled()) throw conflict("Thanh toán SePay chưa được bật");
    var now = Instant.now();
    var existing = attempts.findByBill_IdOrderByCreatedAtDesc(id);
    RoomUtilityPaymentAttempt a = null;
    for (var candidate : existing) {
      if ("PENDING".equals(candidate.getStatus())) {
        if (a == null
            && candidate.studentId().equals(actor)
            && candidate.getExpiresAt().isAfter(now.plusSeconds(30))) a = candidate;
        else candidate.setStatus("EXPIRED");
      }
    }
    if (a == null) {
      a = new RoomUtilityPaymentAttempt();
      a.setId(UUID.randomUUID().toString());
      a.setBill(references.roomUtilityBill(id));
      a.setPaymentCode(codes.nextRoomUtility());
      a.setStudent(references.student(actor));
      a.setAmountVnd(b.getAmount().longValueExact());
      a.setStatus("PENDING");
      a.setCreatedAt(now);
      a.setExpiresAt(now.plusSeconds(sepay.getQrTtlMinutes() * 60L));
      attempts.save(a);
    }
    return new BillPaymentQrResponse(
        id,
        a.getId(),
        a.getPaymentCode(),
        a.getAmountVnd(),
        sepay.getBankCode(),
        sepay.getBankAccountNumber(),
        sepay.getAccountHolder(),
        a.getPaymentCode(),
        qr.build(a.getAmountVnd(), a.getPaymentCode()),
        a.getExpiresAt().atOffset(ZoneOffset.UTC),
        now.atOffset(ZoneOffset.UTC),
        a.getStatus(),
        b.getStatus());
  }

  /** Webhook SePay: ghi nhận tiền về cho đúng hóa đơn bất biến của mã QR. */
  public SepayReviewReason settle(RoomUtilityPaymentAttempt attempt, long amount, long txId) {
    var b = bills.findLockedById(attempt.billId()).orElseThrow();
    if (!b.isUnpaid()) return SepayReviewReason.ALREADY_PAID;
    if (amount != b.getAmount().longValueExact()) return SepayReviewReason.AMOUNT_MISMATCH;
    // QR cũ (sau bàn giao/hết hạn) vẫn thuộc hóa đơn này; không bao giờ trả cho hóa đơn khác.
    var now = Instant.now();
    attempt.setStatus("PAID");
    attempt.setPaidAt(now);
    attempt.setTransaction(references.sepayTransaction(txId));
    attempts.save(attempt);
    b.setPayer(references.student(attempt.studentId()));
    b.setPaymentMethod("SEPAY");
    b.setSepayTransaction(references.sepayTransaction(txId));
    markPaid(b, now);
    for (var other : attempts.findByBill_IdOrderByCreatedAtDesc(b.getId()))
      if (!other.getId().equals(attempt.getId()) && "PENDING".equals(other.getStatus()))
        other.setStatus("EXPIRED");
    notifier.audit("PAY_ROOM_UTILITY_BILL", b.getId(), Map.of("amount", amount, "transactionId", txId));
    notifier.notifyBill(b, "PAID", "Phòng đã thanh toán điện nước", null, false);
    return null;
  }

  /** BQL thu tiền mặt tại văn phòng, kèm số biên lai và chứng từ (ảnh/scan biên lai). */
  public Bill cashPayment(CashPayment req) {
    current.requireStaff();
    var b = lockedBill(req.billId());
    lock(b.roomId());
    if (!b.isUnpaid()) throw conflict("Hóa đơn đã thanh toán");
    attachments.validateExists(req.attachmentIds());
    String payer =
        req.collectedFrom() == null || req.collectedFrom().isBlank() ? null : req.collectedFrom();
    if (payer != null
        && !directory.billMembers(b).contains(payer)
        && !members(b.roomId()).contains(payer))
      throw conflict("Người nộp tiền không thuộc phòng của hóa đơn này");
    var now = Instant.now();
    b.setPayer(references.student(payer));
    b.setPaymentMethod("CASH");
    b.setCashReceiptNo(req.receiptNo().trim());
    b.setCashProofIds(String.join(",", req.attachmentIds()));
    b.setCashCollectedBy(references.user(current.getCurrentUserId()));
    b.setCashNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
    markPaid(b, now);
    for (var attempt : attempts.findByBill_IdOrderByCreatedAtDesc(b.getId()))
      if ("PENDING".equals(attempt.getStatus())) attempt.setStatus("EXPIRED");
    notifier.audit(
        "CASH_PAY_ROOM_UTILITY_BILL",
        b.getId(),
        Map.of(
            "amount", b.getAmount(),
            "receiptNo", b.getCashReceiptNo(),
            "attachmentIds", req.attachmentIds()));
    notifier.notifyBill(
        b,
        "PAID",
        "Phòng đã đóng tiền điện nước",
        "BQL đã thu tiền mặt (biên lai " + b.getCashReceiptNo() + ").",
        false);
    return assembler.toDto(b);
  }

  /** Đánh dấu đã thanh toán: dừng nhắc nợ và báo realtime cho cả phòng. */
  private void markPaid(RoomUtilityBill b, Instant now) {
    b.setStatus(RoomUtilityBill.STATUS_PAID);
    b.setPaidAt(now);
    b.refreshStage();
    // Hết nợ điện nước quá hạn thì thành viên tự về "Đã hoàn tất công nợ" nếu không còn nợ khác.
    dormSettlement.refreshAfterPayment(directory.billMembers(b));
    // Đẩy realtime sau commit cho mọi thành viên: ai đang mở QR của hóa đơn này đều chuyển sang đã thanh toán.
    paymentPublisher.publishRoomUtility(
        directory.billRecipients(b),
        new RoomUtilityPaymentEvent(
            b.getId(), b.roomId(), b.getStatus(), b.getPaymentMethod(), now,
            b.getAmount().longValueExact()));
  }

  // ── Ràng buộc chuyển/trả phòng ─────────────────────────────────────────────────────

  /** Sinh viên có đủ điều kiện điện nước để rời phòng không. */
  public boolean canDepart(String roomId, String studentId) {
    try {
      assertDeparture(roomId, studentId);
      return true;
    } catch (ApiException e) {
      return false;
    }
  }

  /**
   * Việc điện nước sinh viên phải tự xử lý trước khi gửi yêu cầu chuyển/trả phòng: bàn giao vai trò
   * trưởng phòng (khi phòng còn người khác) và đóng hóa đơn. Phòng còn nhiều người thì chỉ tính hóa đơn
   * của kỳ sinh viên có ở; thành viên cuối phải đóng hết hóa đơn của phòng.
   */
  @Transactional(readOnly = true)
  public DepartureIssues departureIssues(String roomId, String studentId) {
    var residents = members(roomId);
    if (!residents.contains(studentId)) return new DepartureIssues(false, null, List.of());
    var room =
        rooms
            .findById(roomId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
    var a = lookupAccount(roomId);
    boolean last = residents.size() == 1;
    var unpaid =
        bills.findByRoom_IdOrderByPeriodToDesc(roomId).stream()
            .filter(RoomUtilityBill::isUnpaid)
            .filter(b -> last || directory.billMembers(b).contains(studentId))
            .map(
                b ->
                    new UnpaidBill(
                        b.getId(), b.getRoomCode(), b.getPeriodFrom(), b.getPeriodTo(), b.getDueAt(),
                        b.getAmount()))
            .toList();
    return new DepartureIssues(
        !last && studentId.equals(a.representativeId()), accountDto(room, a), unpaid);
  }

  /**
   * Kiểm tra ràng buộc điện nước khi BQL duyệt chuyển/trả phòng (bàn giao đại diện, quyết toán cuối, công nợ); không
   * đạt thì 409. Lúc sinh viên gửi yêu cầu dùng {@link #departureIssues}.
   */
  public void assertDeparture(String roomId, String studentId) {
    lock(roomId);
    var a = account(roomId);
    var residents = members(roomId);
    if (!residents.contains(studentId)) return;
    if (residents.size() > 1 && studentId.equals(a.representativeId()))
      throw conflict(
          "Cần bàn giao vai trò đại diện cho thành viên khác và được chấp nhận trước khi chuyển/trả"
              + " phòng");
    var unpaid =
        bills.findByRoom_IdOrderByPeriodToDesc(roomId).stream()
            .filter(RoomUtilityBill::isUnpaid)
            .toList();
    if (residents.size() == 1) {
      if (!unpaid.isEmpty())
        throw conflict("Thành viên cuối phải thanh toán hết điện nước trước khi rời phòng");
      if (a.getLastClosedAt() == null
          || a.getLastClosedAt().isBefore(Instant.now().truncatedTo(ChronoUnit.HOURS))
          || bills.findByRoom_IdOrderByPeriodToDesc(roomId).stream()
              .noneMatch(
                  b ->
                      b.isFinalSettlement()
                          && b.getPeriodTo().equals(a.getLastClosedAt())
                          && directory.billMembers(b).contains(studentId)))
        throw conflict(
            "Cần chốt và quyết toán điện nước cuối phòng đến giờ hiện tại trước khi hoàn tất");
    } else if (!unpaid.isEmpty()) {
      member(roomId, a.representativeId());
      if (a.getDebtConfirmedAt() == null
          || unpaid.stream().anyMatch(b -> b.getIssuedAt().isAfter(a.getDebtConfirmedAt())))
        throw conflict(
            "BQL cần xử lý công nợ và xác nhận người tiếp tục phụ trách trước khi duyệt");
    }
  }

  /** Đại diện hủy đề nghị bàn giao. */
  public Account cancelHandover(String roomId) {
    var room = lock(roomId);
    var a = account(roomId);
    if (!current.getCurrentUserId().equals(a.representativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ đại diện hiện tại được hủy đề nghị bàn giao");
    String proposed = a.proposedRepresentativeId();
    a.setProposedRepresentative(null);
    a.setProposedBy(null);
    notifier.audit("CANCEL_HANDOVER", roomId, Map.of("representativeId", a.representativeId()));
    if (proposed != null)
      notifier.notifyStudentsNow(
          "HANDOVER_CANCELLED:" + UUID.randomUUID(),
          List.of(proposed),
          "Đề nghị bàn giao đã được hủy",
          name(a.representativeId()) + " đã hủy đề nghị bạn làm trưởng phòng.");
    publishAccount(room, a, "CANCELLED");
    return accountDto(room, a);
  }

  /** Xóa tài khoản điện nước trước khi xóa phòng; có lịch sử hóa đơn/bàn giao thì 409. */
  public void prepareRoomDeletion(String roomId) {
    lock(roomId);
    if (!bills.findByRoom_IdOrderByPeriodToDesc(roomId).isEmpty())
      throw conflict("Phòng có lịch sử hóa đơn điện nước, không thể xóa; hãy ngừng sử dụng phòng");
    if (!handovers.findByRoom_IdOrderByCreatedAtDesc(roomId).isEmpty())
      throw conflict("Phòng có lịch sử bàn giao đại diện, không thể xóa; hãy ngừng sử dụng phòng");
    // Only current account state is removed. Bills and handover history are never cascaded away.
    accounts.deleteById(roomId);
    accounts.flush();
  }

  /** Cập nhật tài khoản điện nước sau khi sinh viên rời phòng (bỏ vai trò đại diện nếu có). */
  public void afterDeparture(String roomId, String studentId) {
    lock(roomId);
    var a = account(roomId);
    if (studentId.equals(a.representativeId())) {
      a.setRepresentative(null);
      a.setProposedRepresentative(null);
      a.setProposedBy(null);
    }
    invalidateDebt(a);
  }
}
