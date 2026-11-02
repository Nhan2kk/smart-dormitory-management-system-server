package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.StudentCohortResolver;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;

/**
 * Năm học dùng cho thống kê: bắt đầu từ tháng 8, gồm học kỳ 1 (tháng 8–12) và học kỳ 2 (tháng 1–7
 * của năm sau). Nhãn năm học có dạng {@code 2025-2026}, giống {@link StudentCohortResolver}.
 */
public record AcademicTerm(int startYear) {
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  public static final String SEMESTER_1 = "semester_1";
  public static final String SEMESTER_2 = "semester_2";
  private static final int START_MONTH = 8;
  private static final int MONTHS = 12;

  /** Năm học chứa ngày cho trước (bắt đầu từ tháng 8). */
  public static AcademicTerm of(LocalDate date) {
    return new AcademicTerm(
        date.getMonthValue() >= START_MONTH ? date.getYear() : date.getYear() - 1);
  }

  /** Năm học chứa thời điểm cho trước (giờ Việt Nam). */
  public static AcademicTerm of(Instant instant) {
    return of(instant.atZone(ZONE).toLocalDate());
  }

  /** Năm học hiện tại. */
  public static AcademicTerm current() {
    return of(LocalDate.now(ZONE));
  }

  /** Năm học theo nhãn {@code 2025-2026} hoặc {@code 2025 - 2026}; bỏ trống là năm học hiện tại. */
  public static AcademicTerm parse(String value) {
    if (value == null || value.isBlank()) return current();
    String normalized = StudentCohortResolver.normalize(value);
    if (normalized == null)
      throw new ApiException(HttpStatus.BAD_REQUEST, "Năm học không hợp lệ, cần dạng 2025-2026");
    return new AcademicTerm(Integer.parseInt(normalized.substring(0, 4)));
  }

  /** Học kỳ của một tháng: tháng 8–12 là học kỳ 1, tháng 1–7 là học kỳ 2. */
  public static String semesterOf(YearMonth month) {
    return month.getMonthValue() >= START_MONTH ? SEMESTER_1 : SEMESTER_2;
  }

  /** Nhãn năm học dạng 2025-2026. */
  public String label() {
    return startYear + "-" + (startYear + 1);
  }

  /** Năm học trước. */
  public AcademicTerm previous() {
    return new AcademicTerm(startYear - 1);
  }

  /** 12 tháng của năm học theo thứ tự từ tháng 8 đến tháng 7 năm sau. */
  public List<YearMonth> months() {
    YearMonth first = YearMonth.of(startYear, START_MONTH);
    return IntStream.range(0, MONTHS).mapToObj(first::plusMonths).toList();
  }

  /** Các tháng thuộc học kỳ của năm học. */
  public List<YearMonth> months(String semester) {
    return months().stream().filter(m -> semesterOf(m).equals(semester)).toList();
  }

  /** Thời điểm thuộc năm học này. */
  public boolean contains(Instant instant) {
    return instant != null && of(instant).equals(this);
  }

  /** Thời điểm cuối tháng (đầu tháng sau theo giờ Việt Nam). */
  public static Instant endOf(YearMonth month) {
    return month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant();
  }

  /** Đầu tháng (giờ Việt Nam). */
  public static Instant startOf(YearMonth month) {
    return month.atDay(1).atStartOfDay(ZONE).toInstant();
  }

  /** Các năm học từ năm học chứa {@code earliest} tới năm học hiện tại, mới nhất trước. */
  public static List<String> labelsSince(Instant earliest) {
    int current = current().startYear();
    int first = earliest == null ? current : Math.min(of(earliest).startYear(), current);
    return IntStream.rangeClosed(first, current)
        .map(year -> current - (year - first))
        .mapToObj(year -> new AcademicTerm(year).label())
        .toList();
  }
}
