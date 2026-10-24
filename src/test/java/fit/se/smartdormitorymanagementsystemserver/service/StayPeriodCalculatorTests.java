package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StayPeriodCalculatorTests {
    private static final LocalDate START = LocalDate.of(2026, 9, 25);

    private static BigDecimal used(LocalDate endExclusive) {
        return StayPeriodCalculator.usedMonths(START, endExclusive, 6);
    }

    private static void assertMonths(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void sameDayOrBeforeStartCountsNothing() {
        assertMonths("0", used(START));
        assertMonths("0", used(START.minusDays(3)));
    }

    @Test
    void leftoverUpTo15DaysCountsHalfMonth() {
        assertMonths("0.5", used(START.plusDays(1)));
        assertMonths("0.5", used(START.plusDays(15)));
    }

    @Test
    void leftoverOver15DaysCountsFullMonth() {
        assertMonths("1", used(START.plusDays(16)));
        assertMonths("1", used(START.plusMonths(1)));
    }

    @Test
    void fullMonthsPlusLeftover() {
        // 2 tháng nguyên + 10 ngày lẻ -> 2.5 ; 2 tháng nguyên + 20 ngày lẻ -> 3
        assertMonths("2.5", used(START.plusMonths(2).plusDays(10)));
        assertMonths("3", used(START.plusMonths(2).plusDays(20)));
    }

    @Test
    void usedMonthsIsCappedAtTotalPeriod() {
        assertMonths("6", used(START.plusMonths(7)));
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    @Test
    void monthsInclusiveMatchesSpecTable3() {
        assertMonths("5", StayPeriodCalculator.monthsInclusive(d(2026, 9, 1), d(2027, 1, 31)));
        assertMonths("4.5", StayPeriodCalculator.monthsInclusive(d(2026, 9, 1), d(2027, 1, 15)));
        assertMonths("5", StayPeriodCalculator.monthsInclusive(d(2026, 9, 1), d(2027, 1, 16)));
        assertMonths("4.5", StayPeriodCalculator.monthsInclusive(d(2026, 9, 20), d(2027, 1, 31)));
        assertMonths("1", StayPeriodCalculator.monthsInclusive(d(2026, 9, 1), d(2026, 9, 30)));
        assertMonths("0.5", StayPeriodCalculator.monthsInclusive(d(2026, 9, 1), d(2026, 9, 1)));
    }

    @Test
    void monthsToChargeMatchesSpecTable9() {
        LocalDate start = d(2026, 9, 1);
        LocalDate end = d(2027, 1, 31);
        assertMonths("5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 8, 15)));
        assertMonths("5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 9, 1)));
        assertMonths("5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 9, 10)));
        assertMonths("4.5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 9, 20)));
        assertMonths("4", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 10, 5)));
        assertMonths("3.5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 10, 20)));
        assertMonths("1.5", StayPeriodCalculator.monthsToCharge(start, end, d(2026, 12, 25)));
    }

    @Test
    void transferAndRefundExamplesFromSpec() {
        BigDecimal total = new BigDecimal("5");
        // Chuyển phòng duyệt 16/10: đã ở 01/09 → hết 15/10 = 1,5 tháng, còn 3,5 tháng.
        BigDecimal used = StayPeriodCalculator.usedMonths(d(2026, 9, 1), d(2026, 10, 16), total);
        assertMonths("1.5", used);
        assertMonths("3.5", StayPeriodCalculator.remainingMonths(used, total));
        // Trả phòng dự kiến 25/09 (tính là ngày ở): đã ở 1 tháng, hoàn 4 tháng.
        BigDecimal usedCheckout = StayPeriodCalculator.usedMonths(d(2026, 9, 1), d(2026, 9, 26), total);
        assertMonths("1", usedCheckout);
        assertMonths("4", StayPeriodCalculator.remainingMonths(usedCheckout, total));
        // Trả phòng 31/12: đã ở 4 tháng; hết kỳ 31/01: đã ở 5 tháng, hoàn 0.
        assertMonths("4", StayPeriodCalculator.usedMonths(d(2026, 9, 1), d(2027, 1, 1), total));
        assertMonths("0", StayPeriodCalculator.remainingMonths(
                StayPeriodCalculator.usedMonths(d(2026, 9, 1), d(2027, 2, 1), total), total));
    }

    @Test
    void remainingMonthsIsTotalMinusUsed() {
        assertMonths("5.5", StayPeriodCalculator.remainingMonths(new BigDecimal("0.5"), 6));
        assertMonths("0", StayPeriodCalculator.remainingMonths(new BigDecimal("6.0"), 6));
        assertMonths("6", StayPeriodCalculator.remainingMonths(BigDecimal.ZERO, 6));
    }
}
