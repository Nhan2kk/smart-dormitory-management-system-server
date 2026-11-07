package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Tính các mốc của hóa đơn theo múi giờ Việt Nam: ngày chốt (00:00), ngày nhắc (08:00), ngày thanh
 * toán (23:59) và hết hạn đóng trễ (23:59). Dùng chung cho phát hành hóa đơn, xem trước cấu hình và
 * trang quy định của sinh viên.
 */
@Component
public class BillMilestoneCalculator {
  /** Mọi mốc tài chính tính theo giờ Việt Nam, lưu dạng UTC. */
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  /** Giờ chốt chỉ số. */
  private static final LocalTime CLOSE_TIME = LocalTime.MIDNIGHT;

  /** Giờ hết hạn của ngày thanh toán và ngày cuối được đóng trễ. */
  private static final LocalTime DEADLINE_TIME = LocalTime.of(23, 59);

  /** Giờ gửi nhắc trước hạn. */
  private static final LocalTime REMINDER_TIME = LocalTime.of(8, 0);

  private final EntityReferenceResolver references;

  /** Tạo bộ tính mốc của hóa đơn điện nước. */
  public BillMilestoneCalculator(EntityReferenceResolver references) {
    this.references = references;
  }

  /** Thời điểm chốt (00:00) của ngày {@code day} trong tháng. */
  public static Instant closeAt(YearMonth month, int day) {
    return month.atDay(Math.min(day, month.lengthOfMonth())).atTime(CLOSE_TIME).atZone(ZONE).toInstant();
  }

  /**
   * Hạn thanh toán của kỳ chốt tại {@code periodTo}: ngày thanh toán của tháng chốt nếu sau ngày chốt,
   * ngược lại là ngày thanh toán của tháng sau, lúc 23:59. Chốt thủ công trễ cũng không lùi hạn.
   */
  public Instant dueAt(RoomUtilityPolicy p, Instant periodTo) {
    LocalDate closeDate = periodTo.atZone(ZONE).toLocalDate();
    YearMonth month = YearMonth.from(closeDate);
    LocalDate due = month.atDay(p.dueDay());
    if (!due.isAfter(closeDate)) due = month.plusMonths(1).atDay(p.dueDay());
    return deadline(due);
  }

  /** Thời điểm gửi nhắc: 08:00 của ngày cách ngày thanh toán {@code reminderDays} ngày. */
  public Instant reminderAt(RoomUtilityPolicy p, Instant dueAt) {
    return dueAt.atZone(ZONE).toLocalDate().minusDays(p.reminderDays()).atTime(REMINDER_TIME).atZone(ZONE).toInstant();
  }

  /** Hết hạn đóng trễ: 23:59 của ngày thanh toán cộng {@code lateDays} ngày. */
  public Instant lateUntil(RoomUtilityPolicy p, Instant dueAt) {
    return deadline(dueAt.atZone(ZONE).toLocalDate().plusDays(p.lateDays()));
  }

  /** Ghi các mốc và phiên bản cấu hình vào hóa đơn mới phát hành. */
  public void apply(RoomUtilityBill bill, RoomUtilityPolicy p, String scheduleId) {
    bill.setSchedule(references.roomUtilitySchedule(scheduleId));
    bill.setDueAt(dueAt(p, bill.getPeriodTo()));
    bill.setDueSoonAt(reminderAt(p, bill.getDueAt()));
    bill.setGraceEndsAt(lateUntil(p, bill.getDueAt()));
  }

  /** Số ngày đã qua ngày thanh toán theo ngày lịch Việt Nam (hạn 10/11, hôm nay 12/11 → 2 ngày). */
  public long daysPastDue(Instant dueAt, Instant now) {
    if (!now.isAfter(dueAt)) return 0;
    return Math.max(
        0, ChronoUnit.DAYS.between(dueAt.atZone(ZONE).toLocalDate(), now.atZone(ZONE).toLocalDate()));
  }

  /**
   * Kiểm tra cấu hình trước khi lưu. Trả về danh sách lỗi bằng tiếng Việt, rỗng nghĩa là hợp lệ.
   * Ngày chốt và ngày thanh toán giới hạn 1–28 nên mọi tháng đều có đủ ngày.
   */
  public List<String> validate(RoomUtilityPolicy p) {
    var problems = new ArrayList<String>();
    if (p.closeDay() == p.dueDay()) problems.add("Ngày thanh toán phải khác ngày chốt");
    YearMonth month = YearMonth.now(ZONE);
    long shortestDays = Long.MAX_VALUE;
    boolean lateOverlapsNextClose = false;
    for (int i = 0; i < 12; i++, month = month.plusMonths(1)) {
      Instant close = closeAt(month, p.closeDay());
      Instant due = dueAt(p, close);
      shortestDays =
          Math.min(
              shortestDays,
              ChronoUnit.DAYS.between(close.atZone(ZONE).toLocalDate(), due.atZone(ZONE).toLocalDate()));
      if (!lateUntil(p, due).isBefore(closeAt(month.plusMonths(1), p.closeDay())))
        lateOverlapsNextClose = true;
    }
    if (p.reminderDays() >= shortestDays)
      problems.add(
          "Số ngày nhắc trước hạn phải ít hơn số ngày từ ngày chốt tới ngày thanh toán ("
              + shortestDays
              + " ngày)");
    if (lateOverlapsNextClose)
      problems.add("Thời gian được đóng trễ phải kết thúc trước ngày chốt của kỳ sau");
    return problems;
  }

  /** 23:59 của một ngày (giờ Việt Nam). */
  private static Instant deadline(LocalDate date) {
    return date.atTime(DEADLINE_TIME).atZone(ZONE).toInstant();
  }
}
