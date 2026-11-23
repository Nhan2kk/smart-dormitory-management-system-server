package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementRecurrence;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class AnnouncementRecurrencePlanTest {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private static Instant vn(int year, int month, int day, int hour) {
        return LocalDateTime.of(year, month, day, hour, 0).atZone(VN).toInstant();
    }

    @Test
    void yearlyKeepsTheSameDateAndHour() {
        var plan = new AnnouncementRecurrencePlan(AnnouncementRecurrence.YEARLY, vn(2026, 9, 2, 7), null);
        assertEquals(vn(2027, 9, 2, 7), plan.occurrence(1));
        assertEquals(vn(2030, 9, 2, 7), plan.occurrence(4));
    }

    @Test
    void monthlyOnThe31stFallsBackToMonthEndThenReturns() {
        var plan = new AnnouncementRecurrencePlan(AnnouncementRecurrence.MONTHLY, vn(2027, 1, 31, 8), null);
        assertEquals(vn(2027, 2, 28, 8), plan.occurrence(1));
        assertEquals(vn(2027, 3, 31, 8), plan.occurrence(2));
    }

    @Test
    void dailyAndWeekly() {
        assertEquals(vn(2026, 12, 1, 6),
                new AnnouncementRecurrencePlan(AnnouncementRecurrence.DAILY, vn(2026, 11, 30, 6), null).occurrence(1));
        assertEquals(vn(2026, 12, 14, 6),
                new AnnouncementRecurrencePlan(AnnouncementRecurrence.WEEKLY, vn(2026, 11, 30, 6), null).occurrence(2));
    }

    @Test
    void stopsAfterEndDate() {
        var plan = new AnnouncementRecurrencePlan(AnnouncementRecurrence.WEEKLY, vn(2026, 11, 2, 9), vn(2026, 11, 20, 0));
        assertEquals(vn(2026, 11, 16, 9), plan.occurrence(2));
        assertNull(plan.occurrence(3));
    }

    @Test
    void noneDoesNotRepeat() {
        var plan = new AnnouncementRecurrencePlan(AnnouncementRecurrence.NONE, vn(2026, 11, 2, 9), null);
        assertFalse(plan.repeats());
        assertNull(plan.occurrence(1));
    }
}
