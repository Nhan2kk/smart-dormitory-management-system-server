package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityHandover;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.payment.PaymentCodeGenerator;
import fit.se.smartdormitorymanagementsystemserver.service.payment.VietQrUrlBuilder;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityService {
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private final RoomRepository rooms;
  private final BedRepository beds;
  private final UserRepository users;
  private final RoomUtilityAccountRepository accounts;
  private final RoomUtilityScheduleRepository schedules;
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityHandoverRepository handovers;
  private final RoomUtilityPaymentAttemptRepository attempts;
  private final CurrentUserService current;
  private final UtilityTelemetryClient telemetry;
  private final UtilityPricingService pricing;
  private final ObjectMapper mapper;
  private final RoomUtilityNotificationRepository outbox;
  private final AuditLogService audit;
  private final SepayProperties sepay;
  private final PaymentCodeGenerator codes;
  private final VietQrUrlBuilder qr;
  private final RoomUtilityReportRepository reports;
  private final RoomUtilityViolationRepository violations;
  private final AttachmentService attachments;

  private ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }

  private Room lock(String id) {
    return rooms
        .findUtilityLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng"));
  }

  private RoomUtilityAccount account(String id) {
    return accounts
        .findById(id)
        .orElseGet(
            () -> {
              var a = new RoomUtilityAccount();
              a.setRoomId(id);
              return accounts.save(a);
            });
  }

  private RoomUtilityAccount lookupAccount(String id) {
    return accounts
        .findById(id)
        .orElseGet(
            () -> {
              var a = new RoomUtilityAccount();
              a.setRoomId(id);
              return a;
            });
  }

  private List<String> members(String id) {
    return beds.findByRoomIdOrderByCodeAsc(id).stream()
        .filter(b -> b.getStatus() == BedStatus.OCCUPIED && b.getStudentId() != null)
        .map(Bed::getStudentId)
        .distinct()
        .toList();
  }

  private String name(String id) {
    return id == null ? "" : users.findById(id).map(User::getFullName).orElse(id);
  }

  private void member(String roomId, String studentId) {
    if (!members(roomId).contains(studentId))
      throw new ApiException(HttpStatus.FORBIDDEN, "Sinh viên không đang ở phòng này");
  }

  private void view(String roomId) {
    if (current.requireCurrentUser().getRole() == UserRole.STUDENT)
      member(roomId, current.getCurrentUserId());
    else current.requireStaff();
  }

  private Account accountDto(Room room, RoomUtilityAccount a) {
    return new Account(
        room.getId(),
        room.getCode(),
        a.getRepresentativeId(),
        name(a.getRepresentativeId()),
        a.getProposedRepresentativeId(),
        members(room.getId()).stream().map(id -> new Member(id, name(id))).toList(),
        a.getLastClosedAt(),
        a.getDebtConfirmedAt(),
        a.getDebtResolution());
  }

  public Account mine() {
    current.requireStudent();
    return beds.findByStudentIdAndStatus(current.getCurrentUserId(), BedStatus.OCCUPIED).stream()
        .findFirst()
        .map(b -> detail(b.getRoom().getId()))
        .orElse(null);
  }

  public PaymentStatus paymentStatus(String id) {
    var b =
        bills
            .findById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    String actor = current.getCurrentUserId();
    if (current.requireCurrentUser().getRole() == UserRole.STUDENT
        && !members(b.getRoomId()).contains(actor)
        && !Arrays.asList(b.getMemberIds().split(",")).contains(actor))
      throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không thuộc hóa đơn phòng này");
    var a =
        attempts.findByBillIdOrderByCreatedAtDesc(id).stream()
            .filter(p -> p.getStudentId().equals(actor))
            .findFirst()
            .orElse(null);
    return new PaymentStatus(
        b.getStatus(),
        a == null ? null : a.getStatus(),
        a == null ? null : a.getExpiresAt(),
        Instant.now());
  }

  public Account detail(String roomId) {
    view(roomId);
    var room = lock(roomId);
    return accountDto(room, account(roomId));
  }

  public List<Account> roomAccounts() {
    current.requireStaff();
    return rooms.findAll().stream().map(r -> accountDto(r, lookupAccount(r.getId()))).toList();
  }

  public List<Handover> history(String roomId) {
    view(roomId);
    return handovers.findByRoomIdOrderByCreatedAtDesc(roomId).stream()
        .map(
            h ->
                new Handover(
                    h.getId(),
                    h.getPreviousRepresentativeId(),
                    h.getRepresentativeId(),
                    h.getActorId(),
                    h.getAction(),
                    h.getCreatedAt()))
        .toList();
  }

  private void history(RoomUtilityAccount a, String previous, String action) {
    var h = new RoomUtilityHandover();
    h.setId(UUID.randomUUID().toString());
    h.setRoomId(a.getRoomId());
    h.setPreviousRepresentativeId(previous);
    h.setRepresentativeId(a.getRepresentativeId());
    h.setActorId(current.getCurrentUserId());
    h.setAction(action);
    h.setCreatedAt(Instant.now());
    handovers.save(h);
    audit(action, a.getRoomId(), Map.of("representativeId", a.getRepresentativeId()));
  }

  public Account assign(Assignment req) {
    current.requireStaff();
    var room = lock(req.roomId());
    member(req.roomId(), req.studentId());
    var a = account(req.roomId());
    if (java.util.Objects.equals(a.getRepresentativeId(), req.studentId()))
      return accountDto(room, a);
    if (req.confirmReplacement()
        && !java.util.Objects.equals(a.getRepresentativeId(), req.expectedRepresentativeId()))
      throw conflict("Người đại diện đã thay đổi. Vui lòng tải lại danh sách và xác nhận lại");
    if (a.getRepresentativeId() != null && !req.confirmReplacement())
      throw conflict("Phòng đã có người đại diện. Cần xác nhận trước khi thay đổi");
    String old = a.getRepresentativeId();
    a.setRepresentativeId(req.studentId());
    a.setProposedRepresentativeId(null);
    a.setProposedBy(null);
    invalidateDebt(a);
    history(a, old, "APPOINTED");
    notifyRoom(
        req.roomId(),
        "REPRESENTATIVE:" + UUID.randomUUID(),
        "Người đại diện điện nước",
        "BQL chỉ định " + name(req.studentId()) + " làm đại diện thanh toán điện nước của phòng.");
    return accountDto(room, a);
  }

  public Account propose(Assignment req) {
    var room = lock(req.roomId());
    var a = account(req.roomId());
    String actor = current.getCurrentUserId();
    if (!actor.equals(a.getRepresentativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ người đại diện hiện tại được đề nghị bàn giao");
    member(req.roomId(), actor);
    member(req.roomId(), req.studentId());
    if (actor.equals(req.studentId())) throw conflict("Chọn thành viên khác trong phòng");
    a.setProposedRepresentativeId(req.studentId());
    a.setProposedBy(actor);
    notifyRoom(
        req.roomId(),
        "PROPOSED:" + UUID.randomUUID(),
        "Đề nghị bàn giao đại diện",
        name(actor)
            + " đề nghị "
            + name(req.studentId())
            + " nhận vai trò đại diện. Cần người nhận xác nhận.");
    return accountDto(room, a);
  }

  public Account respond(String roomId, boolean accept) {
    var room = lock(roomId);
    var a = account(roomId);
    String actor = current.getCurrentUserId();
    if (!actor.equals(a.getProposedRepresentativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Bạn không phải người được đề nghị nhận bàn giao");
    member(roomId, actor);
    member(roomId, a.getRepresentativeId());
    String old = a.getRepresentativeId();
    if (accept) {
      a.setRepresentativeId(actor);
      invalidateDebt(a);
      history(a, old, "ACCEPTED");
    }
    a.setProposedRepresentativeId(null);
    a.setProposedBy(null);
    notifyRoom(
        roomId,
        "HANDOVER:" + UUID.randomUUID(),
        "Kết quả bàn giao đại diện",
        name(actor)
            + (accept
                ? " đã chấp nhận vai trò đại diện thanh toán."
                : " đã từ chối nhận bàn giao."));
    return accountDto(room, a);
  }

  private void invalidateDebt(RoomUtilityAccount a) {
    a.setDebtConfirmedAt(null);
    a.setDebtConfirmedBy(null);
    a.setDebtResolution(null);
  }

  public Account confirmDebt(Confirmation req) {
    current.requireStaff();
    var room = lock(req.roomId());
    var a = account(req.roomId());
    member(req.roomId(), a.getRepresentativeId());
    if (req.note().trim().length() < 10)
      throw conflict("Ghi rõ cách xử lý công nợ (ít nhất 10 ký tự)");
    a.setDebtConfirmedAt(Instant.now());
    a.setDebtConfirmedBy(current.getCurrentUserId());
    a.setDebtResolution(req.note().trim());
    history(a, a.getRepresentativeId(), "DEBT_RESPONSIBILITY_CONFIRMED");
    return accountDto(room, a);
  }

  public Account initialize(Initialize req) {
    current.requireStaff();
    var room = lock(req.roomId());
    var a = account(req.roomId());
    if (a.getLastClosedAt() != null) throw conflict("Phòng đã có mốc chốt, không thể khởi tạo lại");
    validateHour(req.from());
    if (req.from().isAfter(Instant.now())) throw conflict("Mốc bắt đầu không được ở tương lai");
    a.setLastClosedAt(req.from());
    return accountDto(room, a);
  }

  public List<Schedule> schedules() {
    current.requireStaff();
    return schedules.findAll().stream()
        .sorted(Comparator.comparing(RoomUtilitySchedule::getEffectiveFrom).reversed())
        .map(this::scheduleDto)
        .toList();
  }

  private Schedule scheduleDto(RoomUtilitySchedule s) {
    var p = policyOf(s);
    return new Schedule(
        s.getId(),
        s.getCloseDay(),
        s.getCloseHour(),
        s.getPaymentDays(),
        s.getDueHour(),
        s.isAutomaticIssue(),
        s.getEffectiveFrom(),
        p.warningHours(),
        p.level2Days(),
        p.violationDays(),
        p.level3Days(),
        p.level3Count());
  }

  /**
   * Ngưỡng cảnh báo/xử lý của một kỳ hóa đơn: cảnh báo mức 1 trước hạn {@code warningHours} giờ, mức 2
   * khi quá hạn {@code level2Days} ngày, ghi lỗi khi quá hạn {@code violationDays} ngày, mức 3 (đề nghị
   * kỷ luật) khi quá hạn {@code level3Days} ngày hoặc phòng có {@code level3Count} kỳ quá hạn trong 12
   * tháng.
   */
  public record Policy(
      int warningHours, int level2Days, int violationDays, int level3Days, int level3Count) {}

  public static final Policy DEFAULT_POLICY = new Policy(72, 2, 4, 15, 3);

  private static int or(Integer value, int fallback) {
    return value == null ? fallback : value;
  }

  static Policy policyOf(RoomUtilitySchedule s) {
    if (s == null) return DEFAULT_POLICY;
    var d = DEFAULT_POLICY;
    return new Policy(
        or(s.getWarningHours(), d.warningHours()),
        or(s.getLevel2OverdueDays(), d.level2Days()),
        or(s.getViolationOverdueDays(), d.violationDays()),
        or(s.getLevel3OverdueDays(), d.level3Days()),
        or(s.getLevel3OverdueCount(), d.level3Count()));
  }

  /** Hóa đơn dùng ngưỡng của cấu hình có hiệu lực lúc phát hành: đổi cấu hình chỉ áp dụng kỳ sau. */
  private Policy policyAt(Instant issuedAt) {
    return policyOf(
        schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(issuedAt).stream()
            .findFirst()
            .orElse(null));
  }

  public Schedule configure(ScheduleInput req) {
    current.requireStaff();
    if (req.effectiveFrom().isBefore(Instant.now()))
      throw conflict("Cấu hình chỉ được áp dụng từ thời điểm tương lai");
    var d = DEFAULT_POLICY;
    var p =
        new Policy(
            or(req.warningHours(), d.warningHours()),
            or(req.level2OverdueDays(), d.level2Days()),
            or(req.violationOverdueDays(), d.violationDays()),
            or(req.level3OverdueDays(), d.level3Days()),
            or(req.level3OverdueCount(), d.level3Count()));
    if (p.warningHours() > req.paymentDays() * 24)
      throw conflict("Thời gian cảnh báo trước hạn không được dài hơn thời gian được đóng tiền");
    if (p.violationDays() <= p.level2Days())
      throw conflict("Mốc ghi lỗi phải sau mốc cảnh báo mức 2 (để sinh viên có thời gian phản hồi)");
    if (p.level3Days() <= p.violationDays())
      throw conflict("Mốc đề nghị kỷ luật (mức 3) phải sau mốc ghi lỗi");
    var s = new RoomUtilitySchedule();
    s.setId(UUID.randomUUID().toString());
    s.setCloseDay(req.closeDay());
    s.setCloseHour(req.closeHour());
    s.setPaymentDays(req.paymentDays());
    s.setDueHour(req.dueHour());
    s.setAutomaticIssue(req.automaticIssue());
    s.setEffectiveFrom(req.effectiveFrom());
    s.setWarningHours(p.warningHours());
    s.setLevel2OverdueDays(p.level2Days());
    s.setViolationOverdueDays(p.violationDays());
    s.setLevel3OverdueDays(p.level3Days());
    s.setLevel3OverdueCount(p.level3Count());
    s.setCreatedBy(current.getCurrentUserId());
    s.setCreatedAt(Instant.now());
    schedules.save(s);
    audit("CONFIGURE_BILLING_SCHEDULE", s.getId(), scheduleDto(s));
    return scheduleDto(s);
  }

  private RoomUtilitySchedule active(Instant at) {
    return schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(at).stream()
        .findFirst()
        .orElseThrow(() -> conflict("Chưa có lịch chốt điện nước có hiệu lực"));
  }

  public static Instant closeAt(YearMonth month, int day, int hour) {
    return month
        .atDay(Math.min(day, month.lengthOfMonth()))
        .atTime(hour, 0)
        .atZone(ZONE)
        .toInstant();
  }

  private void validateHour(Instant t) {
    if (t == null || t.getNano() != 0 || t.getEpochSecond() % 3600 != 0)
      throw conflict("Mốc chốt phải tròn giờ theo dữ liệu công tơ");
  }

  public Preview preview(Issue req) {
    current.requireStaff();
    var room = lock(req.roomId());
    return calculate(room, account(req.roomId()), req.to(), req.finalSettlement());
  }

  private Preview calculate(Room room, RoomUtilityAccount a, Instant to, boolean finalSettlement) {
    validateHour(to);
    if (a.getLastClosedAt() == null) throw conflict("BQL cần khởi tạo mốc chỉ số đầu kỳ cho phòng");
    if (finalSettlement && to.equals(a.getLastClosedAt()) && !to.isAfter(Instant.now())) {
      if (members(room.getId()).size() != 1)
        throw conflict("Chỉ quyết toán cuối phòng khi còn một thành viên");
      member(room.getId(), a.getRepresentativeId());
      if (bills.findByRoomIdOrderByPeriodToDesc(room.getId()).stream()
          .anyMatch(b -> !"PAID".equals(b.getStatus())))
        throw conflict("Thành viên cuối phải thanh toán hết điện nước trước khi rời phòng");
      return new Preview(
          accountDto(room, a),
          to,
          to,
          Instant.now(),
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          "{}");
    }
    if (!to.isAfter(a.getLastClosedAt()) || to.isAfter(Instant.now()))
      throw conflict("Mốc chốt phải sau mốc đã chốt và không ở tương lai");
    if (a.getRepresentativeId() == null) throw conflict("Phòng chưa có người đại diện");
    member(room.getId(), a.getRepresentativeId());
    var schedule = active(to);
    var from = a.getLastClosedAt();
    var data =
        mapper.readTree(
            telemetry.post(
                "rooms/interval-usage",
                Map.of("roomCode", room.getCode(), "from", from.toString(), "to", to.toString())));
    if (!data.path("complete").asBoolean(false))
      throw conflict("Thiếu hoặc trùng dữ liệu công tơ trong kỳ. Chưa thể phát hành hóa đơn.");
    BigDecimal electric = new BigDecimal(data.path("electricityKwh").asText());
    BigDecimal water = new BigDecimal(data.path("waterM3").asText());
    LocalDate first = from.atZone(ZONE).toLocalDate();
    LocalDate last = to.minusNanos(1).atZone(ZONE).toLocalDate();
    var et = pricing.tariffAt("ELECTRICITY", first);
    var wt = pricing.tariffAt("WATER", first);
    var etEnd = pricing.tariffAt("ELECTRICITY", last);
    var wtEnd = pricing.tariffAt("WATER", last);
    if (et == null
        || wt == null
        || etEnd == null
        || wtEnd == null
        || !et.getId().equals(etEnd.getId())
        || !wt.getId().equals(wtEnd.getId()))
      throw conflict(
          "Đơn giá chưa đủ hoặc thay đổi giữa kỳ. Cần chốt tách kỳ tại mốc đổi đơn giá.");
    var e = pricing.calculate(et, electric);
    var w = pricing.calculate(wt, water);
    Instant due =
        to.atZone(ZONE)
            .toLocalDate()
            .plusDays(schedule.getPaymentDays())
            .atTime(schedule.getDueHour(), 0)
            .atZone(ZONE)
            .toInstant();
    if (!due.isAfter(Instant.now()))
      due =
          Instant.now()
              .atZone(ZONE)
              .toLocalDate()
              .plusDays(schedule.getPaymentDays())
              .atTime(schedule.getDueHour(), 0)
              .atZone(ZONE)
              .toInstant();
    return new Preview(
        accountDto(room, a),
        from,
        to,
        due,
        electric,
        water,
        e.estimatedCost().add(w.estimatedCost()),
        mapper.writeValueAsString(Map.of("electricity", e, "water", w, "telemetry", data)));
  }

  public Bill issue(Issue req) {
    current.requireStaff();
    return issueInternal(req);
  }

  public Bill issueInternal(Issue req) {
    var room = lock(req.roomId());
    var a = account(req.roomId());
    var previous =
        bills.findByRoomIdOrderByPeriodToDesc(req.roomId()).stream()
            .filter(
                b ->
                    b.getPeriodTo().equals(req.to())
                        && b.isFinalSettlement() == req.finalSettlement())
            .findFirst();
    if (previous.isPresent()
        && a.getLastClosedAt() != null
        && !req.to().isAfter(a.getLastClosedAt())) return billDto(previous.get());
    if (req.finalSettlement() && members(req.roomId()).size() != 1)
      throw conflict("Chỉ quyết toán cuối phòng khi còn một thành viên");
    var p = calculate(room, a, req.to(), req.finalSettlement());
    var bill = new RoomUtilityBill();
    bill.setFinalSettlement(req.finalSettlement());
    bill.setId(UUID.randomUUID().toString());
    bill.setRoomId(room.getId());
    bill.setRoomCode(room.getCode());
    bill.setPeriodFrom(p.from());
    bill.setPeriodTo(p.to());
    bill.setDueAt(p.dueAt());
    bill.setIssuedAt(Instant.now());
    bill.setRepresentativeId(a.getRepresentativeId());
    bill.setMemberIds(String.join(",", members(room.getId())));
    bill.setElectricityKwh(p.electricityKwh());
    bill.setWaterM3(p.waterM3());
    bill.setAmount(p.amount());
    bill.setPricingSnapshot(p.pricingSnapshot());
    bill.setStatus(p.amount().signum() == 0 ? "PAID" : "PENDING");
    bill.setWarningLevel(0);
    if (p.amount().signum() == 0) {
      bill.setPaidAt(Instant.now());
      bill.setPaymentMethod("ZERO");
    }
    bills.save(bill);
    a.setLastClosedAt(req.to());
    invalidateDebt(a);
    audit(
        "ISSUE_ROOM_UTILITY_BILL",
        bill.getId(),
        Map.of("amount", bill.getAmount(), "from", bill.getPeriodFrom(), "to", bill.getPeriodTo()));
    if (bill.getAmount().signum() == 0) notifyBill(bill, "PAID", "Phòng đã thanh toán điện nước");
    else
      notifyBill(
          bill,
          "ISSUED",
          "Đã đến kỳ đóng tiền điện nước",
          "Hóa đơn kỳ này đã được phát hành, phòng cần đóng trước hạn.");
    return billDto(bill);
  }

  private static boolean unpaid(RoomUtilityBill b) {
    return !"PAID".equals(b.getStatus());
  }

  /** Trước hạn chỉ trưởng phòng được đóng; khi đã quá hạn mọi thành viên đều được đóng thay. */
  private boolean canPay(RoomUtilityBill b, String actor, String representativeId) {
    if (!unpaid(b) || !members(b.getRoomId()).contains(actor)) return false;
    return actor.equals(representativeId) || "OVERDUE".equals(b.getStatus());
  }

  private Bill billDto(RoomUtilityBill b) {
    var a = lookupAccount(b.getRoomId());
    var auth =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    String actor = auth == null ? "" : current.getCurrentUserId();
    var policy = policyAt(b.getIssuedAt());
    var billReports = reports.findByBillIdOrderByCreatedAtAsc(b.getId());
    boolean reported = billReports.stream().anyMatch(r -> r.getReporterId().equals(actor));
    long overdueDays =
        unpaid(b) && Instant.now().isAfter(b.getDueAt())
            ? Duration.between(b.getDueAt(), Instant.now()).toDays()
            : 0;
    String representative =
        a.getRepresentativeId() == null ? b.getRepresentativeId() : a.getRepresentativeId();
    List<fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse> proofs =
        b.getCashProofIds() == null || b.getCashProofIds().isBlank()
            ? List.of()
            : attachments.resolveSummaries(Arrays.asList(b.getCashProofIds().split(",")));
    return new Bill(
        b.getId(),
        b.getRoomId(),
        b.getRoomCode(),
        b.getPeriodFrom(),
        b.getPeriodTo(),
        b.getDueAt(),
        representative,
        name(representative),
        b.getElectricityKwh(),
        b.getWaterM3(),
        b.getAmount(),
        b.getStatus(),
        b.getPaidAt(),
        canPay(b, actor, a.getRepresentativeId()),
        b.getPricingSnapshot(),
        b.isFinalSettlement(),
        b.getWarningLevel() == null ? 0 : b.getWarningLevel(),
        overdueDays,
        b.getLevel1WarnedAt(),
        b.getLevel2WarnedAt(),
        b.getViolationRecordedAt(),
        b.getViolationTarget(),
        b.getLevel3FlaggedAt(),
        b.getDueAt().plus(Duration.ofDays(policy.violationDays())),
        canReport(b, actor, a.getRepresentativeId()) && !reported,
        reported,
        billReports.size(),
        b.getPaymentMethod(),
        b.getPaidBy(),
        name(b.getPaidBy()),
        b.getCashReceiptNo(),
        b.getCashNote(),
        proofs);
  }

  /**
   * Thành viên (không phải trưởng phòng) được báo "trưởng phòng đã thu tiền mà chưa đóng" khi hóa đơn
   * đã quá hạn và chưa tới mốc ghi lỗi.
   */
  private boolean canReport(RoomUtilityBill b, String actor, String representativeId) {
    return unpaid(b)
        && "OVERDUE".equals(b.getStatus())
        && b.getViolationRecordedAt() == null
        && representativeId != null
        && !actor.equals(representativeId)
        && members(b.getRoomId()).contains(actor);
  }

  public List<Bill> search(Search req) {
    boolean student = current.requireCurrentUser().getRole() == UserRole.STUDENT;
    String actor = current.getCurrentUserId();
    var list =
        req.roomId() == null
            ? bills.findAll()
            : bills.findByRoomIdOrderByPeriodToDesc(req.roomId());
    return list.stream()
        .filter(
            b ->
                !student
                    || Arrays.asList(b.getMemberIds().split(",")).contains(actor)
                    || members(b.getRoomId()).contains(actor))
        .filter(
            b ->
                !req.debtOnly()
                    || (!"PAID".equals(b.getStatus()) && b.getDueAt().isBefore(Instant.now())))
        .sorted(Comparator.comparing(RoomUtilityBill::getPeriodTo).reversed())
        .map(this::billDto)
        .toList();
  }

  public BillPaymentQrResponse payment(String id) {
    current.requireStudent();
    var b =
        bills
            .findLockedById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    lock(b.getRoomId());
    String actor = current.getCurrentUserId();
    member(b.getRoomId(), actor);
    // Quá hạn: mọi thành viên được đóng thay để phòng không bị kẹt khi trưởng phòng vắng mặt.
    if (!actor.equals(account(b.getRoomId()).getRepresentativeId())
        && !"OVERDUE".equals(b.getStatus()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ đại diện hiện tại được tạo QR thanh toán toàn bộ hóa đơn");
    if ("PAID".equals(b.getStatus())) throw conflict("Hóa đơn đã thanh toán");
    if (!sepay.isEnabled()) throw conflict("Thanh toán SePay chưa được bật");
    var now = Instant.now();
    var existing = attempts.findByBillIdOrderByCreatedAtDesc(id);
    RoomUtilityPaymentAttempt a = null;
    for (var candidate : existing) {
      if ("PENDING".equals(candidate.getStatus())) {
        if (a == null
            && candidate.getStudentId().equals(actor)
            && candidate.getExpiresAt().isAfter(now.plusSeconds(30))) a = candidate;
        else candidate.setStatus("EXPIRED");
      }
    }
    if (a == null) {
      a = new RoomUtilityPaymentAttempt();
      a.setId(UUID.randomUUID().toString());
      a.setBillId(id);
      a.setPaymentCode(codes.nextRoomUtility());
      a.setStudentId(actor);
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

  public SepayReviewReason settle(RoomUtilityPaymentAttempt attempt, long amount, long txId) {
    var b = bills.findLockedById(attempt.getBillId()).orElseThrow();
    if ("PAID".equals(b.getStatus())) return SepayReviewReason.ALREADY_PAID;
    if (amount != b.getAmount().longValueExact()) return SepayReviewReason.AMOUNT_MISMATCH;
    // Late QR remains attributable to this immutable room bill; never pay a different bill.
    attempt.setStatus("PAID");
    attempt.setPaidAt(Instant.now());
    attempt.setTransactionId(txId);
    attempts.save(attempt);
    b.setStatus("PAID");
    b.setPaidAt(Instant.now());
    b.setPaidBy(attempt.getStudentId());
    b.setPaymentMethod("SEPAY");
    b.setSepayTransactionId(txId);
    for (var other : attempts.findByBillIdOrderByCreatedAtDesc(b.getId()))
      if (!other.getId().equals(attempt.getId()) && "PENDING".equals(other.getStatus()))
        other.setStatus("EXPIRED");
    audit("PAY_ROOM_UTILITY_BILL", b.getId(), Map.of("amount", amount, "transactionId", txId));
    notifyBill(b, "PAID", "Phòng đã thanh toán điện nước");
    return null;
  }

  private void notifyRoom(String roomId, String event, String title, String text) {
    enqueue(
        "ROOM_UTILITY:" + event, members(roomId), title, text, "/student/utilities", null, false);
  }

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZONE);
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZONE);

  static String money(BigDecimal value) {
    return String.format(Locale.ROOT, "%,d", value.longValue()).replace(',', '.') + " ₫";
  }

  private void notifyBill(RoomUtilityBill b, String event, String title) {
    notifyBill(b, event, title, null);
  }

  /** Gửi cho mọi thành viên của kỳ hóa đơn và thành viên đang ở phòng. */
  private void notifyBill(RoomUtilityBill b, String event, String title, String lead) {
    var ids = new HashSet<>(billMembers(b));
    ids.addAll(members(b.getRoomId()));
    var a = account(b.getRoomId());
    String text =
        (lead == null ? "" : lead + " ")
            + "Phòng "
            + b.getRoomCode()
            + " · kỳ "
            + DAY.format(b.getPeriodFrom())
            + " – "
            + DAY.format(b.getPeriodTo())
            + " · tổng "
            + money(b.getAmount())
            + " · hạn "
            + TIME.format(b.getDueAt())
            + " · trưởng phòng: "
            + name(a.getRepresentativeId())
            + ".";
    enqueue(
        "ROOM_UTILITY:" + b.getId() + ":" + event,
        ids,
        title,
        text,
        "/student/utilities",
        b.getId(),
        !event.equals("PAID"));
  }

  private List<String> billMembers(RoomUtilityBill b) {
    return Arrays.stream(b.getMemberIds().split(",")).filter(s -> !s.isBlank()).distinct().toList();
  }

  private List<String> staffIds() {
    return users.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)).stream()
        .map(User::getId)
        .toList();
  }

  private void notifyStaff(RoomUtilityBill b, String event, String title, String text) {
    enqueue(
        "ROOM_UTILITY:" + b.getId() + ":" + event,
        staffIds(),
        title,
        text,
        "/payments",
        b.getId(),
        false);
  }

  public void remind(String id) {
    escalate(id, Instant.now());
  }

  /**
   * Tiến trình cảnh báo/xử lý của một hóa đơn chưa đóng tại thời điểm {@code now} (chạy mỗi phút; mỗi
   * mốc chỉ xử lý một lần, nhiều mốc đã qua được xử lý liền trong một lượt):
   *
   * <ol>
   *   <li>Mức 1: còn {@code warningHours} giờ tới hạn.
   *   <li>Quá hạn: trạng thái OVERDUE, mọi thành viên được đóng thay, báo BQL.
   *   <li>Mức 2: quá hạn {@code level2Days} ngày; thành viên có thể báo trưởng phòng đã thu mà chưa đóng.
   *   <li>Ghi lỗi: quá hạn {@code violationDays} ngày; có báo cáo thì ghi cho trưởng phòng, không thì
   *       cho toàn bộ thành viên của kỳ.
   *   <li>Mức 3: quá hạn {@code level3Days} ngày hoặc phòng đã có {@code level3Count} kỳ quá hạn trong
   *       12 tháng: đề nghị BQL xử lý kỷ luật.
   * </ol>
   */
  public void escalate(String id, Instant now) {
    var b = bills.findLockedById(id).orElseThrow();
    if (!unpaid(b)) return;
    var p = policyAt(b.getIssuedAt());
    int level = b.getWarningLevel() == null ? 0 : b.getWarningLevel();
    if (now.isBefore(b.getDueAt())) {
      if (b.getLevel1WarnedAt() == null
          && !now.isBefore(b.getDueAt().minus(Duration.ofHours(p.warningHours())))) {
        long hours = Math.max(1, Duration.between(now, b.getDueAt()).toHours());
        b.setLevel1WarnedAt(now);
        level = Math.max(level, 1);
        notifyBill(
            b,
            "LEVEL1",
            "Cảnh báo mức 1: sắp hết hạn đóng tiền điện nước",
            "Còn khoảng " + hours + " giờ nữa là hết hạn mà phòng chưa đóng tiền.");
      }
      b.setWarningLevel(level);
      return;
    }
    if (b.getOverdueNotifiedAt() == null) {
      b.setStatus("OVERDUE");
      b.setOverdueNotifiedAt(now);
      level = Math.max(level, 1);
      notifyBill(
          b,
          "OVERDUE",
          "Hóa đơn điện nước đã quá hạn",
          "Phòng chưa đóng tiền đúng hạn. Từ bây giờ mọi thành viên trong phòng đều có thể đóng thay.");
      notifyStaff(
          b,
          "STAFF_OVERDUE",
          "Phòng quá hạn đóng điện nước",
          "Phòng " + b.getRoomCode() + " chưa đóng " + money(b.getAmount()) + ", hạn "
              + TIME.format(b.getDueAt()) + ".");
    }
    // Hóa đơn đã OVERDUE từ trước (phiên bản cũ đã xử lý, hoặc trước khi nâng cấp) vẫn tối thiểu mức 1.
    level = Math.max(level, 1);
    if (!"OVERDUE".equals(b.getStatus())) b.setStatus("OVERDUE");
    long overdueDays = Duration.between(b.getDueAt(), now).toDays();
    Instant violationAt = b.getDueAt().plus(Duration.ofDays(p.violationDays()));
    if (b.getLevel2WarnedAt() == null && overdueDays >= p.level2Days()) {
      b.setLevel2WarnedAt(now);
      level = Math.max(level, 2);
      notifyBill(
          b,
          "LEVEL2",
          "Cảnh báo mức 2: phòng quá hạn đóng điện nước " + overdueDays + " ngày",
          "Nếu trưởng phòng đã thu tiền nhưng chưa đóng, hãy báo trên ứng dụng trước "
              + TIME.format(violationAt)
              + "; nếu không, toàn bộ thành viên phòng sẽ bị ghi lỗi vi phạm.");
      notifyStaff(
          b,
          "STAFF_LEVEL2",
          "Cảnh báo mức 2: phòng " + b.getRoomCode() + " quá hạn " + overdueDays + " ngày",
          "Phòng " + b.getRoomCode() + " còn nợ " + money(b.getAmount()) + ". Hệ thống sẽ ghi lỗi lúc "
              + TIME.format(violationAt) + ".");
    }
    if (b.getViolationRecordedAt() == null && overdueDays >= p.violationDays()) {
      recordViolations(b, (int) overdueDays, now);
      level = Math.max(level, 2);
    }
    if (b.getLevel3FlaggedAt() == null
        && (overdueDays >= p.level3Days()
            || bills.countByRoomIdAndOverdueNotifiedAtAfter(
                    b.getRoomId(), now.minus(Duration.ofDays(365)))
                >= p.level3Count())) {
      b.setLevel3FlaggedAt(now);
      level = 3;
      String reason =
          overdueDays >= p.level3Days()
              ? "quá hạn " + overdueDays + " ngày"
              : "đã quá hạn " + p.level3Count() + " kỳ trong 12 tháng";
      notifyBill(
          b,
          "LEVEL3",
          "Cảnh báo mức 3: phòng bị đề nghị xử lý kỷ luật",
          "Phòng " + reason + ". BQL sẽ xem xét kỷ luật, có thể chấm dứt hợp đồng nội trú.");
      notifyStaff(
          b,
          "STAFF_LEVEL3",
          "Mức 3: đề nghị xử lý kỷ luật phòng " + b.getRoomCode(),
          "Phòng " + b.getRoomCode() + " " + reason + ", còn nợ " + money(b.getAmount())
              + ". Cần BQL quyết định xử lý.");
    }
    b.setWarningLevel(level);
  }

  private void recordViolations(RoomUtilityBill b, int overdueDays, Instant now) {
    var billReports = reports.findByBillIdOrderByCreatedAtAsc(b.getId());
    boolean representative = !billReports.isEmpty();
    List<String> targets =
        representative
            ? billReports.stream().map(RoomUtilityReport::getRepresentativeId).distinct().toList()
            : billMembers(b);
    String reason = representative ? "REPRESENTATIVE_COLLECTED" : "ROOM_UNPAID";
    var existing =
        violations.findByBillId(b.getId()).stream()
            .map(RoomUtilityViolation::getStudentId)
            .collect(java.util.stream.Collectors.toSet());
    for (String studentId : targets) {
      if (existing.contains(studentId)) continue;
      var v = new RoomUtilityViolation();
      v.setId(UUID.randomUUID().toString());
      v.setBillId(b.getId());
      v.setRoomId(b.getRoomId());
      v.setRoomCode(b.getRoomCode());
      v.setStudentId(studentId);
      v.setReason(reason);
      v.setAmount(b.getAmount());
      v.setOverdueDays(overdueDays);
      v.setCreatedAt(now);
      violations.save(v);
      enqueue(
          "ROOM_UTILITY:" + b.getId() + ":VIOLATION:" + studentId,
          List.of(studentId),
          "Bạn bị ghi lỗi vi phạm nội quy tài chính",
          (representative
                  ? "Thành viên phòng đã báo bạn (trưởng phòng) thu tiền điện nước nhưng chưa đóng. "
                  : "Phòng quá hạn đóng điện nước " + overdueDays + " ngày. ")
              + "Lỗi được ghi vào hồ sơ và có thể ảnh hưởng điểm rèn luyện. Phòng "
              + b.getRoomCode() + " còn nợ " + money(b.getAmount()) + ".",
          "/student/utilities",
          b.getId(),
          false);
    }
    b.setViolationRecordedAt(now);
    b.setViolationTarget(representative ? "REPRESENTATIVE" : "ROOM");
    if (representative)
      enqueue(
          "ROOM_UTILITY:" + b.getId() + ":VIOLATION_ROOM",
          members(b.getRoomId()).stream().filter(id -> !targets.contains(id)).toList(),
          "Đã ghi lỗi cho trưởng phòng",
          "Do có báo cáo trưởng phòng đã thu tiền nhưng chưa đóng, chỉ trưởng phòng bị ghi lỗi. Phòng "
              + b.getRoomCode() + " vẫn cần đóng " + money(b.getAmount()) + ".",
          "/student/utilities",
          b.getId(),
          false);
    notifyStaff(
        b,
        "STAFF_VIOLATION",
        "Đã ghi lỗi vi phạm phòng " + b.getRoomCode(),
        "Ghi lỗi cho "
            + (representative ? "trưởng phòng " : "toàn bộ thành viên phòng ")
            + targets.stream().map(this::name).collect(java.util.stream.Collectors.joining(", "))
            + " (quá hạn " + overdueDays + " ngày, nợ " + money(b.getAmount()) + ").");
    audit(
        "RECORD_ROOM_UTILITY_VIOLATION",
        b.getId(),
        Map.of("target", b.getViolationTarget(), "students", targets, "overdueDays", overdueDays));
  }

  // ── Báo cáo trưởng phòng, vi phạm, thu tiền mặt ─────────────────────────

  public Report report(ReportInput req) {
    current.requireStudent();
    String actor = current.getCurrentUserId();
    var b =
        bills
            .findLockedById(req.billId())
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    member(b.getRoomId(), actor);
    if (!unpaid(b)) throw conflict("Hóa đơn đã thanh toán");
    if (!"OVERDUE".equals(b.getStatus()))
      throw conflict("Chỉ báo cáo khi hóa đơn đã quá hạn mà phòng chưa đóng");
    if (b.getViolationRecordedAt() != null)
      throw conflict("Đã quá thời hạn báo cáo, hệ thống đã ghi lỗi cho kỳ này");
    String representative = account(b.getRoomId()).getRepresentativeId();
    if (representative == null) throw conflict("Phòng chưa có trưởng phòng");
    if (actor.equals(representative))
      throw new ApiException(HttpStatus.FORBIDDEN, "Trưởng phòng không thể tự báo cáo");
    if (reports.existsByBillIdAndReporterId(b.getId(), actor))
      throw conflict("Bạn đã báo cáo cho hóa đơn này");
    var r = new RoomUtilityReport();
    r.setId(UUID.randomUUID().toString());
    r.setBillId(b.getId());
    r.setRoomId(b.getRoomId());
    r.setReporterId(actor);
    r.setRepresentativeId(representative);
    r.setContent(req.content().trim());
    r.setCreatedAt(Instant.now());
    reports.save(r);
    Instant violationAt =
        b.getDueAt().plus(Duration.ofDays(policyAt(b.getIssuedAt()).violationDays()));
    notifyStaff(
        b,
        "STAFF_REPORT:" + actor,
        "Báo cáo trưởng phòng chưa đóng điện nước",
        name(actor) + " báo trưởng phòng " + name(representative) + " (phòng " + b.getRoomCode()
            + ") đã thu tiền nhưng chưa đóng: " + r.getContent());
    enqueue(
        "ROOM_UTILITY:" + b.getId() + ":REPORTED_REP",
        List.of(representative),
        "Thành viên phòng đã báo bạn chưa đóng tiền điện nước",
        "Nếu không đóng " + money(b.getAmount()) + " trước " + TIME.format(violationAt)
            + ", bạn sẽ bị ghi lỗi vi phạm nội quy tài chính.",
        "/student/utilities",
        b.getId(),
        true);
    audit(
        "REPORT_ROOM_UTILITY_REPRESENTATIVE", b.getId(), Map.of("representativeId", representative));
    return reportDto(r);
  }

  private Report reportDto(RoomUtilityReport r) {
    return new Report(
        r.getId(),
        r.getBillId(),
        r.getReporterId(),
        name(r.getReporterId()),
        r.getRepresentativeId(),
        name(r.getRepresentativeId()),
        r.getContent(),
        r.getCreatedAt());
  }

  public List<Report> reports(String billId) {
    var b =
        bills
            .findById(billId)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    boolean student = current.requireCurrentUser().getRole() == UserRole.STUDENT;
    if (student) member(b.getRoomId(), current.getCurrentUserId());
    else current.requireStaff();
    String actor = current.getCurrentUserId();
    return reports.findByBillIdOrderByCreatedAtAsc(billId).stream()
        // Sinh viên chỉ thấy báo cáo của chính mình, không lộ ai đã báo trưởng phòng.
        .filter(r -> !student || r.getReporterId().equals(actor))
        .map(this::reportDto)
        .toList();
  }

  private Violation violationDto(RoomUtilityViolation v) {
    var student = users.findById(v.getStudentId()).orElse(null);
    return new Violation(
        v.getId(),
        v.getBillId(),
        v.getRoomId(),
        v.getRoomCode(),
        v.getStudentId(),
        student == null ? v.getStudentId() : student.getFullName(),
        student instanceof fit.se.smartdormitorymanagementsystemserver.models.Student s
            ? s.getStudentCode()
            : null,
        v.getReason(),
        v.getAmount(),
        v.getOverdueDays(),
        v.getCreatedAt());
  }

  public List<Violation> violations(ViolationSearch req) {
    current.requireStaff();
    var list =
        req == null || req.roomId() == null || req.roomId().isBlank()
            ? violations.findAllByOrderByCreatedAtDesc()
            : violations.findByRoomIdOrderByCreatedAtDesc(req.roomId());
    return list.stream().map(this::violationDto).toList();
  }

  public List<Violation> myViolations() {
    current.requireStudent();
    return violations.findByStudentIdOrderByCreatedAtDesc(current.getCurrentUserId()).stream()
        .map(this::violationDto)
        .toList();
  }

  /** BQL thu tiền mặt tại văn phòng, kèm số biên lai và chứng từ (ảnh/scan biên lai). */
  public Bill cashPayment(CashPayment req) {
    current.requireStaff();
    var b =
        bills
            .findLockedById(req.billId())
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn phòng"));
    lock(b.getRoomId());
    if (!unpaid(b)) throw conflict("Hóa đơn đã thanh toán");
    attachments.validateExists(req.attachmentIds());
    String payer =
        req.collectedFrom() == null || req.collectedFrom().isBlank() ? null : req.collectedFrom();
    if (payer != null && !billMembers(b).contains(payer) && !members(b.getRoomId()).contains(payer))
      throw conflict("Người nộp tiền không thuộc phòng của hóa đơn này");
    var now = Instant.now();
    b.setStatus("PAID");
    b.setPaidAt(now);
    b.setPaidBy(payer);
    b.setPaymentMethod("CASH");
    b.setCashReceiptNo(req.receiptNo().trim());
    b.setCashProofIds(String.join(",", req.attachmentIds()));
    b.setCashCollectedBy(current.getCurrentUserId());
    b.setCashNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
    for (var attempt : attempts.findByBillIdOrderByCreatedAtDesc(b.getId()))
      if ("PENDING".equals(attempt.getStatus())) attempt.setStatus("EXPIRED");
    audit(
        "CASH_PAY_ROOM_UTILITY_BILL",
        b.getId(),
        Map.of(
            "amount", b.getAmount(),
            "receiptNo", b.getCashReceiptNo(),
            "attachmentIds", req.attachmentIds()));
    notifyBill(
        b,
        "PAID",
        "Phòng đã đóng tiền điện nước",
        "BQL đã thu tiền mặt (biên lai " + b.getCashReceiptNo() + ").");
    return billDto(b);
  }

  public boolean canDepart(String roomId, String studentId) {
    try {
      assertDeparture(roomId, studentId, true);
      return true;
    } catch (ApiException e) {
      return false;
    }
  }

  public void assertDeparture(String roomId, String studentId, boolean approval) {
    lock(roomId);
    var a = account(roomId);
    var residents = members(roomId);
    if (!residents.contains(studentId)) return;
    if (residents.size() > 1 && studentId.equals(a.getRepresentativeId()))
      throw conflict(
          "Cần bàn giao vai trò đại diện cho thành viên khác và được chấp nhận trước khi chuyển/trả"
              + " phòng");
    var unpaid =
        bills.findByRoomIdOrderByPeriodToDesc(roomId).stream()
            .filter(b -> !"PAID".equals(b.getStatus()))
            .toList();
    if (residents.size() == 1) {
      if (!unpaid.isEmpty())
        throw conflict("Thành viên cuối phải thanh toán hết điện nước trước khi rời phòng");
      if (approval
          && (a.getLastClosedAt() == null
              || a.getLastClosedAt()
                  .isBefore(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS))
              || bills.findByRoomIdOrderByPeriodToDesc(roomId).stream()
                  .noneMatch(
                      b ->
                          b.isFinalSettlement()
                              && b.getPeriodTo().equals(a.getLastClosedAt())
                              && Arrays.asList(b.getMemberIds().split(",")).contains(studentId))))
        throw conflict(
            "Cần chốt và quyết toán điện nước cuối phòng đến giờ hiện tại trước khi hoàn tất");
    } else if (approval && !unpaid.isEmpty()) {
      member(roomId, a.getRepresentativeId());
      if (a.getDebtConfirmedAt() == null
          || unpaid.stream().anyMatch(b -> b.getIssuedAt().isAfter(a.getDebtConfirmedAt())))
        throw conflict(
            "BQL cần xử lý công nợ và xác nhận người tiếp tục phụ trách trước khi duyệt");
    }
  }

  private void enqueue(
      String id,
      Collection<String> ids,
      String title,
      String text,
      String path,
      String billId,
      boolean reminder) {
    if (outbox.existsById(id)) return;
    var n = new RoomUtilityNotification();
    n.setId(id);
    n.setRecipientIds(String.join(",", ids));
    n.setTitle(title);
    n.setContent(text);
    n.setTargetPath(path);
    n.setBillId(billId);
    n.setReminder(reminder);
    n.setCreatedAt(Instant.now());
    outbox.save(n);
  }

  public void issueFailed(String roomId, String message) {
    var room = lock(roomId);
    enqueue(
        "ROOM_UTILITY:CLOSE_FAILED:" + roomId + ":" + LocalDate.now(ZONE),
        users.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)).stream()
            .map(User::getId)
            .toList(),
        "Phòng chưa thể chốt điện nước",
        "Phòng " + room.getCode() + ": " + message,
        "/utilities",
        null,
        false);
  }

  private void audit(String action, String id, Object after) {
    var auth =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    audit.recordSuccessAfterCommit(
        "Điện nước",
        action,
        action,
        "ROOM_UTILITY",
        id,
        id,
        null,
        after,
        auth == null
                || auth
                    instanceof
                    org.springframework.security.authentication.AnonymousAuthenticationToken
            ? null
            : current.requireCurrentUser(),
        Map.of());
  }

  public Account cancelHandover(String roomId) {
    var room = lock(roomId);
    var a = account(roomId);
    if (!current.getCurrentUserId().equals(a.getRepresentativeId()))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ đại diện hiện tại được hủy đề nghị bàn giao");
    a.setProposedRepresentativeId(null);
    a.setProposedBy(null);
    audit("CANCEL_HANDOVER", roomId, Map.of("representativeId", a.getRepresentativeId()));
    return accountDto(room, a);
  }

  public void assertRoomDeletable(String roomId) {
    lock(roomId);
    if (!bills.findByRoomIdOrderByPeriodToDesc(roomId).isEmpty())
      throw conflict("Phòng có lịch sử hóa đơn điện nước, không thể xóa; hãy ngừng sử dụng phòng");
  }

  public void afterDeparture(String roomId, String studentId) {
    lock(roomId);
    var a = account(roomId);
    if (studentId.equals(a.getRepresentativeId())) {
      a.setRepresentativeId(null);
      a.setProposedRepresentativeId(null);
      a.setProposedBy(null);
    }
    invalidateDebt(a);
  }

  public void automaticIssue(String roomId) {
    var room = lock(roomId);
    var a = account(roomId);
    if (members(roomId).isEmpty() || a.getLastClosedAt() == null) return;
    var now = Instant.now();
    var configured = schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(now);
    if (configured.isEmpty()) return;
    var s = configured.getFirst();
    if (!s.isAutomaticIssue()) return;
    // Process the earliest missed monthly cutoff first; never combine several months into one
    // progressive tariff.
    var month = YearMonth.from(a.getLastClosedAt().atZone(ZONE));
    var currentMonth = YearMonth.from(now.atZone(ZONE));
    while (!month.isAfter(currentMonth)) {
      Instant cutoff = closeAt(month, s.getCloseDay(), s.getCloseHour());
      var versions = schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(cutoff);
      if (!versions.isEmpty()) {
        var atCutoff = versions.getFirst();
        cutoff = closeAt(month, atCutoff.getCloseDay(), atCutoff.getCloseHour());
        if (cutoff.isAfter(a.getLastClosedAt())
            && !cutoff.isAfter(now)
            && !cutoff.isBefore(atCutoff.getEffectiveFrom())) {
          issueInternal(new Issue(roomId, cutoff, false));
          return;
        }
      }
      month = month.plusMonths(1);
    }
  }
}
