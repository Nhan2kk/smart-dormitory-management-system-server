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
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.payment.PaymentCodeGenerator;
import fit.se.smartdormitorymanagementsystemserver.service.payment.VietQrUrlBuilder;
import java.math.BigDecimal;
import java.time.*;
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
    return new Schedule(
        s.getId(),
        s.getCloseDay(),
        s.getCloseHour(),
        s.getPaymentDays(),
        s.getDueHour(),
        s.isAutomaticIssue(),
        s.getEffectiveFrom());
  }

  public Schedule configure(ScheduleInput req) {
    current.requireStaff();
    if (req.effectiveFrom().isBefore(Instant.now()))
      throw conflict("Cấu hình chỉ được áp dụng từ thời điểm tương lai");
    var s = new RoomUtilitySchedule();
    s.setId(UUID.randomUUID().toString());
    s.setCloseDay(req.closeDay());
    s.setCloseHour(req.closeHour());
    s.setPaymentDays(req.paymentDays());
    s.setDueHour(req.dueHour());
    s.setAutomaticIssue(req.automaticIssue());
    s.setEffectiveFrom(req.effectiveFrom());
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
    if (p.amount().signum() == 0) bill.setPaidAt(Instant.now());
    bills.save(bill);
    a.setLastClosedAt(req.to());
    invalidateDebt(a);
    audit(
        "ISSUE_ROOM_UTILITY_BILL",
        bill.getId(),
        Map.of("amount", bill.getAmount(), "from", bill.getPeriodFrom(), "to", bill.getPeriodTo()));
    if (bill.getAmount().signum() == 0) notifyBill(bill, "PAID", "Phòng đã thanh toán điện nước");
    else notifyBill(bill, "ISSUED", "Hóa đơn điện nước mới");
    return billDto(bill);
  }

  private Bill billDto(RoomUtilityBill b) {
    var a = lookupAccount(b.getRoomId());
    var auth =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    String actor = auth == null ? "" : current.getCurrentUserId();
    return new Bill(
        b.getId(),
        b.getRoomId(),
        b.getRoomCode(),
        b.getPeriodFrom(),
        b.getPeriodTo(),
        b.getDueAt(),
        a.getRepresentativeId() == null ? b.getRepresentativeId() : a.getRepresentativeId(),
        name(a.getRepresentativeId() == null ? b.getRepresentativeId() : a.getRepresentativeId()),
        b.getElectricityKwh(),
        b.getWaterM3(),
        b.getAmount(),
        b.getStatus(),
        b.getPaidAt(),
        actor.equals(a.getRepresentativeId())
            && members(b.getRoomId()).contains(actor)
            && !"PAID".equals(b.getStatus()),
        b.getPricingSnapshot(),
        b.isFinalSettlement());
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
    if (!actor.equals(account(b.getRoomId()).getRepresentativeId()))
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

  private void notifyBill(RoomUtilityBill b, String event, String title) {
    var ids = new HashSet<>(Arrays.asList(b.getMemberIds().split(",")));
    ids.addAll(members(b.getRoomId()));
    var a = account(b.getRoomId());
    String text =
        "Phòng "
            + b.getRoomCode()
            + "; kỳ "
            + b.getPeriodFrom().atZone(ZONE).toLocalDate()
            + " đến "
            + b.getPeriodTo().atZone(ZONE).toLocalDate()
            + "; tổng "
            + b.getAmount()
            + " VNĐ; hạn "
            + b.getDueAt().atZone(ZONE)
            + "; người đại diện cần thanh toán: "
            + name(a.getRepresentativeId())
            + "; trạng thái "
            + b.getStatus();
    enqueue(
        "ROOM_UTILITY:" + b.getId() + ":" + event,
        ids,
        title,
        text,
        "/student/utilities",
        b.getId(),
        !event.equals("PAID"));
  }

  public void remind(String id) {
    var b = bills.findLockedById(id).orElseThrow();
    if ("PAID".equals(b.getStatus())) return;
    var now = Instant.now();
    if (!now.isBefore(b.getDueAt())) {
      if (b.getDueReminderAt() == null) {
        notifyBill(b, "DUE", "Đến hạn đóng điện nước");
        b.setDueReminderAt(now);
      }
      if (now.isAfter(b.getDueAt()) && b.getOverdueNotifiedAt() == null) {
        b.setStatus("OVERDUE");
        notifyBill(b, "OVERDUE", "Hóa đơn điện nước quá hạn");
        enqueue(
            "ROOM_UTILITY:" + id + ":STAFF_OVERDUE",
            users.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)).stream()
                .map(User::getId)
                .toList(),
            "Phòng còn công nợ điện nước",
            "Phòng " + b.getRoomCode() + " còn nợ " + b.getAmount() + " VNĐ. BQL cần xử lý.",
            "/payments",
            id,
            true);
        b.setOverdueNotifiedAt(now);
      }
    } else if (!now.isBefore(b.getDueAt().minusSeconds(900))) {
      if (b.getMinuteReminderAt() == null) {
        notifyBill(b, "15_MINUTES", "Nhắc thanh toán điện nước trước hạn 15 phút");
        b.setMinuteReminderAt(now);
      }
    } else if (!now.isBefore(b.getDueAt().minusSeconds(86400)) && b.getDayReminderAt() == null) {
      notifyBill(b, "ONE_DAY", "Nhắc thanh toán điện nước trước hạn 1 ngày");
      b.setDayReminderAt(now);
    }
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
