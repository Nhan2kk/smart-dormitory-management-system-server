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

    @Test
    void remainingMonthsIsTotalMinusUsed() {
        assertMonths("5.5", StayPeriodCalculator.remainingMonths(new BigDecimal("0.5"), 6));
        assertMonths("0", StayPeriodCalculator.remainingMonths(new BigDecimal("6.0"), 6));
        assertMonths("6", StayPeriodCalculator.remainingMonths(BigDecimal.ZERO, 6));
    }
}
