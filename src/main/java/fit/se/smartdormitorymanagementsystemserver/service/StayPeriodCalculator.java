package fit.se.smartdormitorymanagementsystemserver.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Quy tắc tính tiền thuê theo thời gian đã ở, dùng chung cho chuyển phòng và trả phòng.
 * <p>Số tháng đã ở = số tháng nguyên + phần lẻ: phần lẻ từ 1 đến 15 ngày tính NỬA tháng (0.5), trên 15 ngày
 * tính TRỌN 1 tháng, 0 ngày lẻ thì không tính thêm. Số tháng còn lại (được tính tiền) = tổng kỳ - đã ở. */
public final class StayPeriodCalculator {
    /** Phần lẻ tối đa (ngày) vẫn chỉ tính nửa tháng. */
    static final long HALF_MONTH_MAX_DAYS = 15;

    private static final BigDecimal HALF_MONTH = new BigDecimal("0.5");

    private StayPeriodCalculator() {}

    /** Số tháng đã ở trong khoảng [start, endExclusive), chặn trong [0, totalMonths]. */
    public static BigDecimal usedMonths(LocalDate start, LocalDate endExclusive, long totalMonths) {
        if (start == null || endExclusive == null || !endExclusive.isAfter(start) || totalMonths <= 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        long fullMonths = ChronoUnit.MONTHS.between(start, endExclusive);
        long leftoverDays = ChronoUnit.DAYS.between(start.plusMonths(fullMonths), endExclusive);
        BigDecimal used = BigDecimal.valueOf(fullMonths);
        if (leftoverDays > 0) {
            used = used.add(leftoverDays <= HALF_MONTH_MAX_DAYS ? HALF_MONTH : BigDecimal.ONE);
        }
        return used.min(BigDecimal.valueOf(totalMonths)).setScale(1, RoundingMode.UNNECESSARY);
    }

    /** Số tháng còn lại của kỳ = totalMonths - usedMonths (>= 0). */
    public static BigDecimal remainingMonths(BigDecimal usedMonths, long totalMonths) {
        return BigDecimal.valueOf(totalMonths).subtract(usedMonths).max(BigDecimal.ZERO).setScale(1);
    }
}
