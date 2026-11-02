package fit.se.smartdormitorymanagementsystemserver.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Quy tắc 15 ngày, dùng chung cho kỳ lưu trú, tính tiền đăng ký, chuyển phòng và trả phòng.
 * <p>Số tháng = số tháng nguyên + phần lẻ: phần lẻ từ 1 đến 15 ngày tính NỬA tháng (0.5), từ 16 ngày tính
 * TRỌN 1 tháng, 0 ngày lẻ thì không tính thêm. Kết quả luôn là bội số của 0.5 và luôn làm tròn lên. */
public final class StayPeriodCalculator {
    /** Phần lẻ tối đa (ngày) vẫn chỉ tính nửa tháng. */
    static final long HALF_MONTH_MAX_DAYS = 15;

    private static final BigDecimal HALF_MONTH = new BigDecimal("0.5");

    /** Lớp tiện ích, không tạo đối tượng. */
    private StayPeriodCalculator() {}

    /** Số tháng trong khoảng [start, endExclusive), không chặn trên. */
    public static BigDecimal months(LocalDate start, LocalDate endExclusive) {
        if (start == null || endExclusive == null || !endExclusive.isAfter(start)) {
            return BigDecimal.ZERO.setScale(1);
        }
        long fullMonths = ChronoUnit.MONTHS.between(start, endExclusive);
        long leftoverDays = ChronoUnit.DAYS.between(start.plusMonths(fullMonths), endExclusive);
        BigDecimal result = BigDecimal.valueOf(fullMonths);
        if (leftoverDays > 0) {
            result = result.add(leftoverDays <= HALF_MONTH_MAX_DAYS ? HALF_MONTH : BigDecimal.ONE);
        }
        return result.setScale(1, RoundingMode.UNNECESSARY);
    }

    /** Tính(A, B): số tháng từ A đến HẾT ngày B (ngày B tính là ngày ở). */
    public static BigDecimal monthsInclusive(LocalDate start, LocalDate endInclusive) {
        return endInclusive == null ? BigDecimal.ZERO.setScale(1) : months(start, endInclusive.plusDays(1));
    }

    /**
     * Số tháng phải đóng khi đăng ký một kỳ: đăng ký trước hoặc đúng ngày bắt đầu kỳ thì đóng cả kỳ (N), đăng ký
     * trong kỳ thì đóng Tính(ngày đăng ký, ngày kết thúc kỳ).
     */
    public static BigDecimal monthsToCharge(LocalDate termStart, LocalDate termEnd, LocalDate registrationDate) {
        if (registrationDate == null || !registrationDate.isAfter(termStart)) {
            return monthsInclusive(termStart, termEnd);
        }
        return monthsInclusive(registrationDate, termEnd);
    }

    /** Số tháng đã ở trong khoảng [start, endExclusive), chặn trong [0, totalMonths]. */
    public static BigDecimal usedMonths(LocalDate start, LocalDate endExclusive, long totalMonths) {
        return usedMonths(start, endExclusive, BigDecimal.valueOf(totalMonths));
    }

    /** Số tháng đã ở trong khoảng [start, endExclusive), chặn trong [0, totalMonths]. */
    public static BigDecimal usedMonths(LocalDate start, LocalDate endExclusive, BigDecimal totalMonths) {
        if (totalMonths == null || totalMonths.signum() <= 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return months(start, endExclusive).min(totalMonths).setScale(1, RoundingMode.HALF_UP);
    }

    /** Số tháng còn lại của kỳ = totalMonths - usedMonths (>= 0). */
    public static BigDecimal remainingMonths(BigDecimal usedMonths, long totalMonths) {
        return remainingMonths(usedMonths, BigDecimal.valueOf(totalMonths));
    }

    /** Số tháng còn lại của kỳ = totalMonths - usedMonths (>= 0). */
    public static BigDecimal remainingMonths(BigDecimal usedMonths, BigDecimal totalMonths) {
        return totalMonths.subtract(usedMonths).max(BigDecimal.ZERO).setScale(1, RoundingMode.HALF_UP);
    }
}
