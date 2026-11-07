package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityScheduleRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quản lý các phiên bản cấu hình lịch chốt và thanh toán: lưu, xem lịch sử, xem trước mốc của một
 * tháng mẫu, và trả quy định đang áp dụng cho sinh viên.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityScheduleService {
    private final EntityReferenceResolver references;
  private final RoomUtilityScheduleRepository schedules;
  private final BillMilestoneCalculator calculator;
  private final CurrentUserService current;
  private final RoomUtilityNotifier notifier;
  private final RoomUtilityDirectory directory;

  /** Phiên bản có hiệu lực tại thời điểm {@code at} (nếu có). */
  public Optional<RoomUtilitySchedule> activeAt(Instant at) {
    return schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(at).stream()
        .filter(version -> !RoomUtilityPolicy.DEFAULT_SCHEDULE_ID.equals(version.getId()))
        .findFirst();
  }

  /**
   * Mốc chốt tự động kế tiếp sau {@code after} và không muộn hơn {@code now}, hoặc rỗng nếu chưa tới
   * lịch.
   *
   * <p>Mỗi tháng có thể có nhiều mốc ứng viên (mỗi phiên bản cấu hình một ngày chốt). Một mốc chỉ hợp
   * lệ khi chính phiên bản sinh ra nó đang có hiệu lực tại mốc đó. Nhờ vậy khi đổi lịch (ví dụ từ
   * ngày 1 sang ngày 20), kỳ ngày 1 của lịch cũ vẫn được chốt riêng, không bị gộp vào kỳ ngày 20.
   * Trả về mốc sớm nhất để các kỳ bị lỡ được chốt lần lượt từng kỳ.
   */
  public Optional<Instant> nextCutoff(Instant after, Instant now) {
    return firstCutoffAfter(after, YearMonth.from(now.atZone(BillMilestoneCalculator.ZONE)))
        .filter(cutoff -> !cutoff.isAfter(now));
  }

  /**
   * Mốc chốt hợp lệ đầu tiên sau {@code after} dù đã tới hay chưa (tìm trong 24 tháng): dùng để cho
   * BQL biết kỳ chốt sắp tới của một phòng.
   */
  public Optional<Instant> upcomingCutoff(Instant after) {
    return firstCutoffAfter(
        after, YearMonth.from(after.atZone(BillMilestoneCalculator.ZONE)).plusMonths(24));
  }

  /** Mốc hợp lệ sớm nhất sau {@code after}, chỉ xét tới hết tháng {@code last}. */
  private Optional<Instant> firstCutoffAfter(Instant after, YearMonth last) {
    var versions =
        schedules.findAll().stream()
            .filter(version -> !RoomUtilityPolicy.DEFAULT_SCHEDULE_ID.equals(version.getId()))
            .sorted(Comparator.comparing(RoomUtilitySchedule::getEffectiveFrom))
            .toList();
    if (versions.isEmpty()) return Optional.empty();
    YearMonth month = YearMonth.from(after.atZone(BillMilestoneCalculator.ZONE));
    for (; !month.isAfter(last); month = month.plusMonths(1)) {
      Instant best = null;
      for (var version : versions) {
        Instant cutoff = BillMilestoneCalculator.closeAt(month, version.getCloseDay());
        if (!cutoff.isAfter(after)) continue;
        if (!version.getId().equals(activeIn(versions, cutoff))) continue;
        if (best == null || cutoff.isBefore(best)) best = cutoff;
      }
      if (best != null) return Optional.of(best);
    }
    return Optional.empty();
  }

  /** ID phiên bản có hiệu lực tại {@code at} trong danh sách đã sắp xếp tăng dần theo hiệu lực. */
  private static String activeIn(List<RoomUtilitySchedule> sortedVersions, Instant at) {
    String id = null;
    for (var v : sortedVersions) {
      if (v.getEffectiveFrom().isAfter(at)) break;
      id = v.getId();
    }
    return id;
  }

  /** Lịch sử các phiên bản, mới nhất trước. */
  public List<Schedule> schedules() {
    current.requireStaff();
    return schedules.findAll().stream()
        .filter(version -> !RoomUtilityPolicy.DEFAULT_SCHEDULE_ID.equals(version.getId()))
        .sorted(Comparator.comparing(RoomUtilitySchedule::getEffectiveFrom).reversed())
        .map(this::dto)
        .toList();
  }

  /** Lưu một phiên bản mới. Thời điểm hiệu lực phải ở tương lai; phiên bản cũ giữ làm lịch sử. */
  public Schedule configure(ScheduleInput req) {
    current.requireStaff();
    if (req.effectiveFrom() == null) throw conflict("Chọn thời điểm cấu hình bắt đầu có hiệu lực");
    if (req.effectiveFrom().isBefore(Instant.now()))
      throw conflict("Cấu hình chỉ được áp dụng từ thời điểm tương lai");
    var policy = policyOf(req);
    var problems = calculator.validate(policy);
    if (!problems.isEmpty()) throw conflict(problems.getFirst());
    // Lịch đang/sẽ áp dụng ngay trước thời điểm hiệu lực mới: "lịch cũ" trong thông báo cho sinh viên.
    var previous = activeAt(req.effectiveFrom()).orElse(null);
    var s = new RoomUtilitySchedule();
    s.setId(UUID.randomUUID().toString());
    s.setCloseDay(req.closeDay());
    s.setDueDay(req.dueDay());
    s.setLateDays(req.lateDays());
    s.setReminderDays(req.reminderDays());
    s.setAutomaticIssue(req.automaticIssue());
    s.setEffectiveFrom(req.effectiveFrom());
    s.setCreator(references.user(current.getCurrentUserId()));
    s.setCreatedAt(Instant.now());
    schedules.save(s);
    var result = dto(s);
    notifier.audit("CONFIGURE_BILLING_SCHEDULE", s.getId(), result);
    notifyStudents(previous, s);
    return result;
  }

  /**
   * Báo cho toàn bộ sinh viên đang ở KTX: lịch cũ → lịch mới, thời điểm hiệu lực và kỳ chốt đầu tiên
   * theo lịch mới. Ghi vào outbox cùng transaction nên chỉ gửi khi lưu thành công; ID theo phiên bản
   * nên không gửi trùng.
   */
  private void notifyStudents(RoomUtilitySchedule previous, RoomUtilitySchedule next) {
    var recipients = directory.residentIds();
    if (recipients.isEmpty()) return;
    String firstClose =
        RoomUtilityNotifier.TIME.format(firstCloseFrom(next.getCloseDay(), next.getEffectiveFrom()));
    String text =
        (previous == null ? "" : "Lịch cũ: " + describe(previous) + ". ")
            + "Lịch mới: "
            + describe(next)
            + ". Áp dụng từ "
            + RoomUtilityNotifier.TIME.format(next.getEffectiveFrom())
            + ", kỳ chốt đầu tiên theo lịch mới lúc "
            + firstClose
            + ".";
    notifier.enqueue(
        "ROOM_UTILITY:SCHEDULE_CHANGED:" + next.getId(),
        recipients,
        "Thay đổi lịch chốt điện nước",
        text,
        RoomUtilityNotifier.STUDENT_PATH,
        null,
        false);
  }

  /** Mốc chốt đầu tiên theo ngày chốt, không sớm hơn {@code from}. */
  static Instant firstCloseFrom(int closeDay, Instant from) {
    YearMonth month = YearMonth.from(from.atZone(BillMilestoneCalculator.ZONE));
    Instant close = BillMilestoneCalculator.closeAt(month, closeDay);
    return close.isBefore(from) ? BillMilestoneCalculator.closeAt(month.plusMonths(1), closeDay) : close;
  }

  /**
   * Mô tả ngắn một phiên bản lịch: "chốt chỉ số ngày 1, thanh toán tới ngày 10, được đóng trễ 5 ngày,
   * nhắc trước 3 ngày".
   */
  static String describe(RoomUtilitySchedule s) {
    return String.format(
        "chốt chỉ số ngày %d hằng tháng, thanh toán tới ngày %d%s, được đóng trễ %d ngày, nhắc trước %d ngày",
        s.getCloseDay(),
        s.getDueDay(),
        s.getDueDay() <= s.getCloseDay() ? " tháng sau" : "",
        s.getLateDays(),
        s.getReminderDays());
  }

  /** Tính thử các mốc của cấu hình (chưa lưu) cho một tháng mẫu. */
  public SchedulePreview preview(SchedulePreviewInput req) {
    current.requireStaff();
    var policy = policyOf(req.schedule());
    var problems = calculator.validate(policy);
    if (!problems.isEmpty()) throw conflict(problems.getFirst());
    YearMonth month =
        req.month() == null || req.month().isBlank()
            ? YearMonth.now(BillMilestoneCalculator.ZONE)
            : YearMonth.parse(req.month());
    return example(policy, month);
  }

  /** Quy định đang áp dụng cho sinh viên, kèm mốc của kỳ chốt trong tháng hiện tại làm ví dụ. */
  public PolicyView policy() {
    current.requireCurrentUser();
    var now = Instant.now();
    var active = activeAt(now).orElse(null);
    var policy = RoomUtilityPolicy.of(active);
    return new PolicyView(
        active == null ? null : dto(active),
        example(policy, YearMonth.now(BillMilestoneCalculator.ZONE)));
  }

  /** Các mốc khi chốt đúng lịch trong {@code month}. */
  public SchedulePreview example(RoomUtilityPolicy policy, YearMonth month) {
    Instant close = BillMilestoneCalculator.closeAt(month, policy.closeDay());
    Instant due = calculator.dueAt(policy, close);
    return new SchedulePreview(
        month.toString(),
        close,
        calculator.reminderAt(policy, due),
        due,
        calculator.lateUntil(policy, due));
  }

  /** Chính sách điện nước từ dữ liệu lịch gửi lên. */
  private static RoomUtilityPolicy policyOf(ScheduleInput r) {
    return new RoomUtilityPolicy(r.closeDay(), r.dueDay(), r.lateDays(), r.reminderDays());
  }

  /** Phiên bản lịch trả về. */
  private Schedule dto(RoomUtilitySchedule s) {
    return new Schedule(
        s.getId(),
        s.getCloseDay(),
        s.getDueDay(),
        s.getLateDays(),
        s.getReminderDays(),
        s.isAutomaticIssue(),
        s.getEffectiveFrom(),
        s.getCreatedAt());
  }

  /** Lỗi 409 với thông điệp. */
  private static ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }
}
