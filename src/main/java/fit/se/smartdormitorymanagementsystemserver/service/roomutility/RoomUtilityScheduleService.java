package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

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
 * Quản lý các phiên bản cấu hình lịch chốt và mốc xử lý: lưu, xem lịch sử, xem trước mốc của một
 * tháng mẫu, và trả quy định đang áp dụng cho sinh viên.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityScheduleService {
  private final RoomUtilityScheduleRepository schedules;
  private final BillMilestoneCalculator calculator;
  private final CurrentUserService current;
  private final RoomUtilityNotifier notifier;

  /** Phiên bản có hiệu lực tại thời điểm {@code at} (nếu có). */
  public Optional<RoomUtilitySchedule> activeAt(Instant at) {
    return schedules.findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(at).stream()
        .findFirst();
  }

  /** Quy tắc có hiệu lực tại {@code at}; chưa có cấu hình nào thì dùng mặc định. */
  public RoomUtilityPolicy policyAt(Instant at) {
    return RoomUtilityPolicy.of(activeAt(at).orElse(null));
  }

  /** Lịch sử các phiên bản, mới nhất trước. */
  public List<Schedule> schedules() {
    current.requireStaff();
    return schedules.findAll().stream()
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
    var s = new RoomUtilitySchedule();
    s.setId(UUID.randomUUID().toString());
    s.setCloseDay(req.closeDay());
    s.setCloseHour(req.closeHour());
    s.setDueDayOfMonth(req.dueDayOfMonth());
    s.setDueHour(req.dueHour());
    s.setDueMinute(req.dueMinute());
    // Cột cũ (NOT NULL): lưu số ngày từ chốt tới hạn của tháng hiệu lực để tham khảo.
    s.setPaymentDays(
        calculator.paymentDaysOf(
            policy, YearMonth.from(req.effectiveFrom().atZone(BillMilestoneCalculator.ZONE))));
    s.setMinPaymentDays(req.minPaymentDays());
    s.setDueSoonWarningHours(req.dueSoonWarningHours());
    s.setDailyReminderHour(req.dailyReminderHour());
    s.setGracePeriodDays(req.gracePeriodDays());
    s.setFinalWarningHoursBeforeGraceEnd(req.finalWarningHoursBeforeGraceEnd());
    s.setSuspensionEnabled(req.suspensionEnabled());
    s.setDisciplineOverdueDays(req.disciplineOverdueDays());
    s.setDisciplineViolationCount(req.disciplineViolationCount());
    s.setDisciplineWindowMonths(req.disciplineWindowMonths());
    s.setAutomaticIssue(req.automaticIssue());
    s.setEffectiveFrom(req.effectiveFrom());
    s.setCreatedBy(current.getCurrentUserId());
    s.setCreatedAt(Instant.now());
    schedules.save(s);
    var result = dto(s);
    notifier.audit("CONFIGURE_BILLING_SCHEDULE", s.getId(), result);
    return result;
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

  /** Các mốc khi chốt đúng lịch trong {@code month} và phát hành ngay lúc chốt. */
  public SchedulePreview example(RoomUtilityPolicy policy, YearMonth month) {
    Instant close = BillMilestoneCalculator.closeAt(month, policy.closeDay(), policy.closeHour());
    Instant due = calculator.dueAt(policy, close, close);
    var m = calculator.milestones(policy, due);
    return new SchedulePreview(
        month.toString(),
        close,
        m.dueSoonAt(),
        due,
        calculator.firstDailyReminderAt(due, policy.dailyReminderHour()),
        m.finalWarningAt(),
        m.graceEndsAt(),
        m.disciplineAt(),
        calculator.paymentDaysOf(policy, month));
  }

  private RoomUtilityPolicy policyOf(ScheduleInput r) {
    return new RoomUtilityPolicy(
        r.closeDay(),
        r.closeHour(),
        r.dueDayOfMonth(),
        r.dueHour(),
        r.dueMinute(),
        0,
        r.minPaymentDays(),
        r.dueSoonWarningHours(),
        r.dailyReminderHour(),
        r.gracePeriodDays(),
        r.finalWarningHoursBeforeGraceEnd(),
        r.suspensionEnabled(),
        r.disciplineOverdueDays(),
        r.disciplineViolationCount(),
        r.disciplineWindowMonths());
  }

  private Schedule dto(RoomUtilitySchedule s) {
    var p = RoomUtilityPolicy.of(s);
    return new Schedule(
        s.getId(),
        s.getCloseDay(),
        s.getCloseHour(),
        s.getDueDayOfMonth(),
        s.getDueHour(),
        p.dueMinute(),
        s.getPaymentDays(),
        p.minPaymentDays(),
        p.dueSoonWarningHours(),
        p.dailyReminderHour(),
        p.gracePeriodDays(),
        p.finalWarningHoursBeforeGraceEnd(),
        p.suspensionEnabled(),
        p.disciplineOverdueDays(),
        p.disciplineViolationCount(),
        p.disciplineWindowMonths(),
        s.isAutomaticIssue(),
        s.getEffectiveFrom(),
        s.getCreatedAt());
  }

  private static ApiException conflict(String text) {
    return new ApiException(HttpStatus.CONFLICT, text);
  }
}
