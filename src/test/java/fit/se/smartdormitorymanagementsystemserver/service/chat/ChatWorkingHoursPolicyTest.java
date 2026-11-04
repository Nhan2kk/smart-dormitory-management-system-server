package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatSettings;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatWorkingHoursPolicyTest {
    ChatWorkingHoursPolicy policy=new ChatWorkingHoursPolicy();
    ChatSettings settings=new ChatSettings();
    Instant at(String local) { return LocalDateTime.parse(local).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(); }
    @Test void openingIsInclusiveAndClosingIsExclusive() {
        assertFalse(policy.isOpen(settings,at("2026-11-04T07:29:59")));
        assertTrue(policy.isOpen(settings,at("2026-11-04T07:30:00")));
        assertFalse(policy.isOpen(settings,at("2026-11-04T11:30:00")));
        assertTrue(policy.isOpen(settings,at("2026-11-04T13:30:00")));
        assertFalse(policy.isOpen(settings,at("2026-11-04T17:00:00")));
    }
    @Test void lunchAndSundayResolveToNextActualShift() {
        assertEquals(at("2026-11-04T13:30:00"),policy.nextOpen(settings,at("2026-11-04T11:30:00")));
        assertEquals(at("2026-11-09T07:30:00"),policy.nextOpen(settings,at("2026-11-07T20:00:00")));
    }
    @Test void noticeIsSentOncePerOffHoursInterval() {
        Instant first=at("2026-11-07T20:00:00");
        assertTrue(policy.needsNotice(settings,null,first));
        assertFalse(policy.needsNotice(settings,first,at("2026-11-08T22:00:00")));
        assertTrue(policy.needsNotice(settings,first,at("2026-11-09T20:00:00")));
        assertFalse(policy.needsNotice(settings,first,at("2026-11-09T08:00:00")));
    }
    @Test void slaExcludesLunchNightAndSunday() {
        assertEquals(30,policy.workingMinutes(settings,at("2026-11-04T11:15:00"),at("2026-11-04T13:45:00")));
        assertEquals(30,policy.workingMinutes(settings,at("2026-11-07T16:45:00"),at("2026-11-09T07:45:00")));
    }
    @Test void customTimezoneAndSingleWeeklyShiftWork() {
        settings.setTimezone("UTC"); settings.setWorkingHours(List.of(new ChatSettings.WorkingHour(3,LocalTime.of(9,0),LocalTime.of(10,0))));
        assertEquals(Instant.parse("2026-11-11T09:00:00Z"),policy.nextOpen(settings,Instant.parse("2026-11-04T10:00:00Z")));
    }
}
