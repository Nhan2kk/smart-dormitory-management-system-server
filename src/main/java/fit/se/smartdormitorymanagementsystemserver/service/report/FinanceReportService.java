package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.AcademicYearRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.DebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.DebtRow;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RevenueResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RevenueRow;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thống kê doanh thu (khoản đã thu, xếp theo tháng thanh toán) và công nợ (khoản phải thu, xếp
 * theo tháng phát sinh) từ {@link ReportChargeCollector}.
 */
@Service
public class FinanceReportService {
  /** Khoản chưa thu có hạn trong khoảng này được coi là đang nhắc (sắp tới hạn). */
  private static final Duration REMINDER_WINDOW = Duration.ofDays(7);

  private final ReportChargeCollector collector;

  /** Tạo dịch vụ báo cáo tài chính dùng bộ gom khoản thu. */
  public FinanceReportService(ReportChargeCollector collector) {
    this.collector = collector;
  }

  /** Doanh thu đã thu theo tháng và loại khoản trong năm học. */
  @Transactional(readOnly = true)
  public RevenueResponse revenue(AcademicYearRequest request) {
    AcademicTerm term = AcademicTerm.parse(request == null ? null : request.academicYear());
    List<ReportCharge> paid =
        collector.collect().stream().filter(c -> c.paid() && c.paidAt() != null).toList();
    return new RevenueResponse(
        term.label(),
        term.previous().label(),
        academicYears(paid.stream().map(ReportCharge::paidAt)),
        revenueRows(term, paid),
        revenueRows(term.previous(), paid));
  }

  /** Công nợ chưa thu trong năm học kèm trạng thái quá hạn. */
  @Transactional(readOnly = true)
  public DebtResponse debts(AcademicYearRequest request) {
    AcademicTerm term = AcademicTerm.parse(request == null ? null : request.academicYear());
    Instant now = Instant.now();
    List<ReportCharge> charges =
        collector.collect().stream().filter(c -> c.issuedAt() != null).toList();
    List<DebtRow> rows =
        charges.stream()
            .filter(c -> term.contains(c.issuedAt()))
            .map(c -> debtRow(term, c, now))
            .sorted(Comparator.comparing(DebtRow::issuedDate).reversed())
            .toList();
    return new DebtResponse(
        term.label(), academicYears(charges.stream().map(ReportCharge::issuedAt)), rows);
  }

  /** Các dòng doanh thu theo tháng của năm học. */
  private static List<RevenueRow> revenueRows(AcademicTerm term, List<ReportCharge> paid) {
    return paid.stream()
        .filter(c -> term.contains(c.paidAt()))
        .map(
            c -> {
              YearMonth month = YearMonth.from(c.paidAt().atZone(AcademicTerm.ZONE));
              return new RevenueRow(
                  c.id(),
                  term.label(),
                  AcademicTerm.semesterOf(month),
                  month.getYear(),
                  month.getMonthValue(),
                  orEmpty(c.building()),
                  orEmpty(c.room()),
                  c.category(),
                  c.amount());
            })
        .toList();
  }

  /** Một dòng công nợ của khoản thu. */
  private static DebtRow debtRow(AcademicTerm term, ReportCharge charge, Instant now) {
    YearMonth month = YearMonth.from(charge.issuedAt().atZone(AcademicTerm.ZONE));
    String status = debtStatus(charge, now);
    long overdueDays =
        "overdue".equals(status) && charge.dueAt() != null
            ? Math.max(0, ChronoUnit.DAYS.between(charge.dueAt(), now))
            : 0;
    return new DebtRow(
        charge.id(),
        term.label(),
        AcademicTerm.semesterOf(month),
        month.getYear(),
        month.getMonthValue(),
        orEmpty(charge.studentCode()),
        orEmpty(charge.studentName()),
        orEmpty(charge.building()),
        orEmpty(charge.room()),
        charge.category(),
        charge.amount(),
        charge.issuedAt(),
        charge.dueAt(),
        overdueDays,
        status);
  }

  /** Trạng thái khoản: đã thu, quá hạn hoặc chưa đến hạn. */
  private static String debtStatus(ReportCharge charge, Instant now) {
    if (charge.paid()) return "paid";
    if (charge.status() == PaymentLedgerStatus.OVERDUE
        || (charge.dueAt() != null && charge.dueAt().isBefore(now))) return "overdue";
    Instant reminderFrom =
        charge.dueSoonAt() != null
            ? charge.dueSoonAt()
            : charge.dueAt() == null ? null : charge.dueAt().minus(REMINDER_WINDOW);
    return reminderFrom != null && !now.isBefore(reminderFrom) ? "reminder" : "new";
  }

  /** Danh sách năm học có dữ liệu để chọn. */
  private static List<String> academicYears(Stream<Instant> dates) {
    return AcademicTerm.labelsSince(
        dates.filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null));
  }

  /** Chuỗi; null thì rỗng. */
  private static String orEmpty(String value) {
    return value == null ? "" : value;
  }
}
