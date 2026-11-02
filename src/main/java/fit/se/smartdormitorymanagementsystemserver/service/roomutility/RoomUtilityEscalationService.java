package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityReportRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đưa một hóa đơn chưa đóng qua các giai đoạn theo thời gian. Scheduler gọi {@link #advance} mỗi phút
 * cho mọi hóa đơn chưa đóng. Mỗi mốc chỉ xử lý một lần (dựa trên các cột *NotifiedAt/*RecordedAt);
 * nếu server tắt qua nhiều mốc thì lần chạy sau xử lý liền các mốc đã qua.
 *
 * <pre>
 * IN_TERM → DUE_SOON → OVERDUE_IN_GRACE → GRACE_FINAL_WARNING
 *         → (VIOLATION_PENDING_REVIEW) → VIOLATION_RECORDED → DISCIPLINE_PROPOSED
 * Đã đóng ở bất kỳ đâu → PAID, dừng.
 * </pre>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RoomUtilityEscalationService {
  private final RoomUtilityBillRepository bills;
  private final RoomUtilityReportRepository reports;
  private final RoomUtilityScheduleService schedules;
  private final BillMilestoneCalculator calculator;
  private final RoomUtilityNotifier notifier;
  private final RoomUtilityViolationService violations;
  private final RoomUtilityDisciplineService discipline;

  /** Xử lý mọi mốc của hóa đơn đã tới tại thời điểm {@code now}. */
  public void advance(String billId, Instant now) {
    var b = bills.findLockedById(billId).orElseThrow();
    if (!b.isUnpaid()) {
      b.refreshStage();
      return;
    }
    // Quy tắc đúng phiên bản đã chụp lúc phát hành (scheduleId), không tra lại theo thời gian.
    var policy = schedules.policyOfBill(b);
    // Hóa đơn phát hành trước bản 3 chưa có mốc: tính bổ sung từ hạn đóng sẵn có.
    // Đồng thời ghi snapshot để các lần quét sau đọc đúng phiên bản này.
    calculator.fillMissing(
        b,
        policy,
        b.scheduleId() != null ? b.scheduleId() : schedules.snapshotIdAt(b.getIssuedAt()));
    handleDueSoon(b, now);
    if (!now.isBefore(b.getDueAt())) {
      handleOverdue(b, now);
      handleFinalWarning(b, now);
      handleGraceEnd(b, policy, now);
      handleDiscipline(b, now);
      handleDailyReminder(b, now);
    }
    b.refreshStage();
  }

  /** Còn {@code dueSoonWarningHours} giờ tới hạn: nhắc cả phòng một lần. */
  private void handleDueSoon(RoomUtilityBill b, Instant now) {
    if (b.getDueSoonNotifiedAt() != null
        || now.isBefore(b.getDueSoonAt())
        || !now.isBefore(b.getDueAt())) return;
    b.setDueSoonNotifiedAt(now);
    long hours = Math.max(1, Duration.between(now, b.getDueAt()).toHours());
    notifier.notifyBill(
        b,
        "DUE_SOON",
        "Sắp hết hạn đóng tiền điện nước",
        "Còn khoảng " + hours + " giờ nữa là hết hạn mà phòng chưa đóng tiền.",
        true);
  }

  /** Qua hạn đóng: chuyển OVERDUE, mọi thành viên được đóng thay, báo phòng và BQL (một lần). */
  private void handleOverdue(RoomUtilityBill b, Instant now) {
    if (!RoomUtilityBill.STATUS_OVERDUE.equals(b.getStatus()))
      b.setStatus(RoomUtilityBill.STATUS_OVERDUE);
    if (b.getOverdueNotifiedAt() != null) return;
    b.setOverdueNotifiedAt(now);
    notifier.notifyBill(
        b,
        "OVERDUE",
        "Hóa đơn điện nước đã quá hạn",
        "Phòng chưa đóng tiền đúng hạn. Từ bây giờ mọi thành viên trong phòng đều có thể đóng thay."
            + " Nếu tới "
            + RoomUtilityNotifier.TIME.format(b.getGraceEndsAt())
            + " (hết ân hạn) phòng vẫn chưa đóng, hệ thống sẽ ghi lỗi vi phạm.",
        true);
    notifier.notifyStaff(
        b,
        "STAFF_OVERDUE",
        "Phòng quá hạn đóng điện nước",
        "Phòng "
            + b.getRoomCode()
            + " chưa đóng "
            + RoomUtilityNotifier.money(b.getAmount())
            + ", hạn "
            + RoomUtilityNotifier.TIME.format(b.getDueAt())
            + ", hết ân hạn "
            + RoomUtilityNotifier.TIME.format(b.getGraceEndsAt())
            + ".");
  }

  /** Trước khi hết ân hạn {@code finalWarningHoursBeforeGraceEnd} giờ: cảnh báo cuối (một lần). */
  private void handleFinalWarning(RoomUtilityBill b, Instant now) {
    if (b.getFinalWarningNotifiedAt() != null
        || now.isBefore(b.getFinalWarningAt())
        || !now.isBefore(b.getGraceEndsAt())) return;
    b.setFinalWarningNotifiedAt(now);
    String graceEnd = RoomUtilityNotifier.TIME.format(b.getGraceEndsAt());
    notifier.notifyBill(
        b,
        "FINAL_WARNING",
        "Cảnh báo cuối: sắp ghi lỗi vi phạm",
        "Nếu tới "
            + graceEnd
            + " phòng vẫn chưa đóng, toàn bộ thành viên sẽ bị ghi lỗi vi phạm"
            + (Boolean.TRUE.equals(b.getSuspensionEnabled()) ? " và có thể bị tạm ngưng điện nước" : "")
            + ". Nếu trưởng phòng đã thu tiền mà chưa đóng, hoặc có thành viên không góp tiền, hãy"
            + " gửi báo cáo trên ứng dụng trước thời điểm này.",
        true);
    notifier.notifyStaff(
        b,
        "STAFF_FINAL_WARNING",
        "Phòng " + b.getRoomCode() + " sắp bị ghi lỗi",
        "Phòng "
            + b.getRoomCode()
            + " còn nợ "
            + RoomUtilityNotifier.money(b.getAmount())
            + ". Hệ thống sẽ ghi lỗi lúc "
            + graceEnd
            + ". Hãy xét các báo cáo của phòng trước thời điểm này.");
  }

  /**
   * Hết ân hạn: còn báo cáo chờ xét thì hoãn ghi lỗi và báo BQL; không còn thì ghi lỗi (kéo theo đề
   * nghị tạm ngưng và kiểm tra tái phạm).
   */
  private void handleGraceEnd(RoomUtilityBill b, RoomUtilityPolicy policy, Instant now) {
    if (b.getViolationRecordedAt() != null || now.isBefore(b.getGraceEndsAt())) return;
    long pending =
        reports.findByBill_IdOrderByCreatedAtAsc(b.getId()).stream()
            .filter(r -> r.currentStatus() == UtilityReportStatus.PENDING)
            .count();
    if (pending > 0) {
      if (b.getViolationReviewHeldAt() != null) return;
      b.setViolationReviewHeldAt(now);
      notifier.notifyStaff(
          b,
          "STAFF_REVIEW_HELD",
          "Phòng " + b.getRoomCode() + ": cần xét báo cáo để ghi lỗi",
          "Đã hết ân hạn nhưng còn "
              + pending
              + " báo cáo chưa xét. Hệ thống hoãn ghi lỗi tới khi BQL xét xong.");
      notifier.notifyBill(
          b,
          "REVIEW_HELD",
          "Đang chờ BQL xét báo cáo",
          "Đã hết ân hạn. BQL đang xét báo cáo của phòng trước khi ghi lỗi vi phạm.",
          true);
      return;
    }
    violations.record(b, policy, now);
  }

  /** Quá hạn {@code disciplineOverdueDays} ngày: đề nghị kỷ luật cả phòng (một lần). */
  private void handleDiscipline(RoomUtilityBill b, Instant now) {
    if (b.getDisciplineProposedAt() != null || now.isBefore(b.getDisciplineAt())) return;
    discipline.proposeForOverdueBill(b, calculator.overdueDays(b.getDueAt(), now), now);
  }

  /**
   * Nhắc nợ hằng ngày: từ ngày sau hạn đóng, mỗi ngày từ {@code dailyReminderHour} giờ gửi một
   * thông báo cho cả phòng. BQL cũng được nhắc hằng ngày nếu còn báo cáo chờ xét đang chặn việc ghi
   * lỗi.
   */
  private void handleDailyReminder(RoomUtilityBill b, Instant now) {
    if (b.getDailyReminderHour() == null) return;
    var local = now.atZone(BillMilestoneCalculator.ZONE);
    LocalDate today = local.toLocalDate();
    LocalDate dueDate = b.getDueAt().atZone(BillMilestoneCalculator.ZONE).toLocalDate();
    if (!today.isAfter(dueDate)
        || local.getHour() < b.getDailyReminderHour()
        || today.equals(b.getLastDailyReminderOn())) return;
    b.setLastDailyReminderOn(today);
    long days = calculator.overdueDays(b.getDueAt(), now);
    notifier.notifyBill(
        b,
        "DAILY:" + today,
        "Nhắc đóng tiền điện nước: đã quá hạn " + days + " ngày",
        "Phòng vẫn chưa đóng tiền điện nước. " + nextStep(b, now),
        true);
    if (b.getViolationReviewHeldAt() != null && b.getViolationRecordedAt() == null)
      notifier.notifyStaff(
          b,
          "STAFF_REVIEW_PENDING:" + today,
          "Nhắc xét báo cáo phòng " + b.getRoomCode(),
          "Phòng "
              + b.getRoomCode()
              + " đã hết ân hạn nhưng còn báo cáo chưa xét, việc ghi lỗi đang bị hoãn.");
  }

  /** Câu mô tả bước xử lý tiếp theo dùng trong nhắc nợ hằng ngày. */
  private String nextStep(RoomUtilityBill b, Instant now) {
    if (b.getViolationRecordedAt() == null && now.isBefore(b.getGraceEndsAt()))
      return "Hết ân hạn lúc "
          + RoomUtilityNotifier.TIME.format(b.getGraceEndsAt())
          + ", sau đó hệ thống sẽ ghi lỗi vi phạm.";
    if (b.getViolationRecordedAt() == null)
      return "Đã hết ân hạn, BQL đang xét báo cáo của phòng trước khi ghi lỗi vi phạm.";
    if (b.getDisciplineProposedAt() == null)
      return "Đã ghi lỗi vi phạm. Nếu tới "
          + RoomUtilityNotifier.TIME.format(b.getDisciplineAt())
          + " vẫn chưa đóng, phòng sẽ bị đề nghị xử lý kỷ luật.";
    return "Phòng đã bị đề nghị xử lý kỷ luật. Hãy đóng tiền ngay.";
  }
}
