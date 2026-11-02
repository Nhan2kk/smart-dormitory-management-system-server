package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Tính hạn đóng và các mốc xử lý của hóa đơn theo múi giờ Việt Nam. Lớp không có trạng thái, dùng
 * chung cho: phát hành hóa đơn, xem trước cấu hình và trang quy định của sinh viên.
 */
@Component
public class BillMilestoneCalculator {
  private final EntityReferenceResolver references;
  /** Mọi mốc tài chính tính theo giờ Việt Nam, lưu dạng UTC. */
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  /** Tạo bộ tính mốc của hóa đơn điện nước. */
  public BillMilestoneCalculator(EntityReferenceResolver references) {
    this.references = references;
  }

  /** Thời điểm chốt của một tháng; ngày vượt quá độ dài tháng thì lấy ngày cuối tháng. */
  public static Instant closeAt(YearMonth month, int day, int hour) {
    return month
        .atDay(Math.min(day, month.lengthOfMonth()))
        .atTime(hour, 0)
        .atZone(ZONE)
        .toInstant();
  }

  /**
   * Hạn đóng của hóa đơn chốt tại {@code periodTo}, phát hành lúc {@code issuedAt}.
   *
   * <ol>
   *   <li>Hạn = ngày chốt + {@code paymentDays} ngày, lúc giờ hạn. Ví dụ chốt 01/11, hạn sau 9 ngày →
   *       23:59 10/11.
   *   <li>Phiên bản đã lưu theo kiểu "ngày X trong tháng" ({@code dueDayOfMonth}) giữ cách tính cũ: ngày X
   *       của tháng chốt, nếu không sau ngày chốt thì ngày X tháng sau.
   *   <li>Phát hành trễ: hạn không sớm hơn ngày phát hành + {@code paymentDays} ngày (phiên bản cũ có lưu
   *       {@code minPaymentDays} thì dùng số đó).
   * </ol>
   */
  public Instant dueAt(RoomUtilityPolicy p, Instant periodTo, Instant issuedAt) {
    LocalDate closeDate = periodTo.atZone(ZONE).toLocalDate();
    LocalDate dueDate;
    if (p.dueDayOfMonth() == null) {
      dueDate = closeDate.plusDays(p.paymentDays());
    } else {
      dueDate = dayOf(YearMonth.from(closeDate), p.dueDayOfMonth());
      if (!dueDate.isAfter(closeDate))
        dueDate = dayOf(YearMonth.from(closeDate).plusMonths(1), p.dueDayOfMonth());
    }
    Instant due = at(dueDate, p);
    int lateIssueDays = p.minPaymentDays() == null ? p.paymentDays() : p.minPaymentDays();
    Instant earliest = at(issuedAt.atZone(ZONE).toLocalDate().plusDays(lateIssueDays), p);
    return due.isBefore(earliest) ? earliest : due;
  }

  /** Các mốc tính từ hạn đóng. Ân hạn và kỷ luật cộng theo ngày lịch nên giữ nguyên giờ hạn. */
  public BillMilestones milestones(RoomUtilityPolicy p, Instant dueAt) {
    ZonedDateTime due = dueAt.atZone(ZONE);
    Instant graceEnds = due.plusDays(p.gracePeriodDays()).toInstant();
    return new BillMilestones(
        dueAt.minus(Duration.ofHours(p.dueSoonWarningHours())),
        dueAt,
        graceEnds.minus(Duration.ofHours(p.finalWarningHoursBeforeGraceEnd())),
        graceEnds,
        due.plusDays(p.disciplineOverdueDays()).toInstant());
  }

  /** Ghi các mốc và snapshot cấu hình vào hóa đơn mới phát hành. */
  public void apply(RoomUtilityBill bill, RoomUtilityPolicy p, String scheduleId) {
    var m = milestones(p, bill.getDueAt());
    bill.setSchedule(references.roomUtilitySchedule(scheduleId));
    bill.setDueSoonAt(m.dueSoonAt());
    bill.setFinalWarningAt(m.finalWarningAt());
    bill.setGraceEndsAt(m.graceEndsAt());
    bill.setDisciplineAt(m.disciplineAt());
    bill.setDailyReminderHour(p.dailyReminderHour());
    bill.setSuspensionEnabled(p.suspensionEnabled());
  }

  /**
   * Hóa đơn phát hành trước bản 3 chưa có mốc: tính bổ sung từ hạn đóng sẵn có (không đổi hạn) theo
   * cấu hình có hiệu lực lúc phát hành.
   */
  public void fillMissing(RoomUtilityBill bill, RoomUtilityPolicy p, String scheduleId) {
    if (bill.getGraceEndsAt() == null) apply(bill, p, scheduleId);
  }

  /** Lần nhắc nợ hằng ngày đầu tiên: ngày sau ngày hạn đóng, lúc {@code dailyReminderHour}. */
  public Instant firstDailyReminderAt(Instant dueAt, int dailyReminderHour) {
    return dueAt
        .atZone(ZONE)
        .toLocalDate()
        .plusDays(1)
        .atTime(dailyReminderHour, 0)
        .atZone(ZONE)
        .toInstant();
  }

  /** Số ngày quá hạn theo ngày lịch Việt Nam (hạn 10/11, hôm nay 12/11 → 2 ngày). */
  public long overdueDays(Instant dueAt, Instant now) {
    if (!now.isAfter(dueAt)) return 0;
    return Math.max(
        0,
        ChronoUnit.DAYS.between(
            dueAt.atZone(ZONE).toLocalDate(), now.atZone(ZONE).toLocalDate()));
  }

  /**
   * Kiểm tra các quy tắc phải thỏa trước khi lưu cấu hình. Trả về danh sách lỗi bằng tiếng Việt, rỗng
   * nghĩa là hợp lệ.
   */
  public List<String> validate(RoomUtilityPolicy p) {
    var problems = new ArrayList<String>();
    long shortestHours = shortestPaymentWindowHours(p);
    if (shortestHours < 24)
      problems.add("Hạn đóng phải sau thời điểm chốt ít nhất 1 ngày ở mọi tháng");
    if (p.dueSoonWarningHours() >= shortestHours)
      problems.add(
          "Thời gian nhắc sắp hết hạn ("
              + p.dueSoonWarningHours()
              + " giờ) phải ngắn hơn khoảng từ lúc chốt tới hạn đóng ("
              + shortestHours
              + " giờ ở tháng ngắn nhất)");
    if (!dueBeforeNextClose(p))
      problems.add("Hạn đóng phải trước lần chốt chỉ số kế tiếp ở mọi tháng (giảm số ngày hạn đóng)");
    if (p.finalWarningHoursBeforeGraceEnd() >= p.gracePeriodDays() * 24)
      problems.add("Cảnh báo cuối phải nằm trong thời gian ân hạn (ít hơn ân hạn × 24 giờ)");
    if (p.disciplineOverdueDays() <= p.gracePeriodDays())
      problems.add("Mốc đề nghị kỷ luật phải sau khi hết ân hạn");
    return problems;
  }

  /** Khoảng ngắn nhất (giờ) từ lúc chốt tới hạn đóng trong 12 tháng tới. */
  private long shortestPaymentWindowHours(RoomUtilityPolicy p) {
    long shortest = Long.MAX_VALUE;
    YearMonth month = YearMonth.now(ZONE);
    for (int i = 0; i < 12; i++, month = month.plusMonths(1)) {
      Instant close = closeAt(month, p.closeDay(), p.closeHour());
      // Tính như phát hành đúng lúc chốt nên không bị kéo dài bởi quy tắc phát hành trễ.
      Instant due = dueWithoutMinimum(p, close);
      shortest = Math.min(shortest, Duration.between(close, due).toHours());
    }
    return shortest;
  }

  /** Hạn đóng của mỗi kỳ trong 12 tháng tới đều rơi trước mốc chốt của kỳ sau. */
  private boolean dueBeforeNextClose(RoomUtilityPolicy p) {
    YearMonth month = YearMonth.now(ZONE);
    for (int i = 0; i < 12; i++, month = month.plusMonths(1)) {
      Instant close = closeAt(month, p.closeDay(), p.closeHour());
      Instant nextClose = closeAt(month.plusMonths(1), p.closeDay(), p.closeHour());
      if (!dueWithoutMinimum(p, close).isBefore(nextClose)) return false;
    }
    return true;
  }

  /** Hạn đóng theo ngày cấu hình trong tháng sau mốc chốt, chưa áp số ngày tối thiểu. */
  private Instant dueWithoutMinimum(RoomUtilityPolicy p, Instant periodTo) {
    var noMinimum =
        new RoomUtilityPolicy(
            p.closeDay(),
            p.closeHour(),
            p.dueDayOfMonth(),
            p.dueHour(),
            p.dueMinute(),
            p.paymentDays(),
            0,
            p.dueSoonWarningHours(),
            p.dailyReminderHour(),
            p.gracePeriodDays(),
            p.finalWarningHoursBeforeGraceEnd(),
            p.suspensionEnabled(),
            p.disciplineOverdueDays(),
            p.disciplineViolationCount(),
            p.disciplineWindowMonths());
    return dueAt(noMinimum, periodTo, periodTo);
  }

  /** Số ngày (làm tròn xuống) từ lúc chốt tới hạn đóng của một tháng, để lưu cột cũ paymentDays. */
  public int paymentDaysOf(RoomUtilityPolicy p, YearMonth month) {
    Instant close = closeAt(month, p.closeDay(), p.closeHour());
    return (int) Duration.between(close, dueWithoutMinimum(p, close)).toDays();
  }

  /** Ngày trong tháng; vượt số ngày của tháng thì lấy ngày cuối. */
  private static LocalDate dayOf(YearMonth month, int day) {
    return month.atDay(Math.min(day, month.lengthOfMonth()));
  }

  /** Thời điểm của ngày theo giờ/phút hạn đóng (giờ Việt Nam). */
  private static Instant at(LocalDate date, RoomUtilityPolicy p) {
    return date.atTime(p.dueHour(), p.dueMinute()).atZone(ZONE).toInstant();
  }
}
