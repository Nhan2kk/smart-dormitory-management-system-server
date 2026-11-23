package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.AnnouncementRecurrence;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Tính các lần gửi lặp lại của thông báo theo giờ Việt Nam. Lần thứ n luôn tính từ mốc đầu tiên (không cộng dồn từ
 * lần trước) nên gửi ngày 31 hằng tháng vẫn về đúng ngày cuối tháng ở tháng ngắn rồi trở lại ngày 31.
 */
public final class AnnouncementRecurrencePlan {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AnnouncementRecurrence recurrence;
    private final Instant anchor;
    private final Instant endsAt;

    /** Kế hoạch lặp từ mốc {@code anchor}, dừng sau {@code endsAt} (null = lặp mãi). */
    public AnnouncementRecurrencePlan(AnnouncementRecurrence recurrence, Instant anchor, Instant endsAt) {
        this.recurrence = recurrence == null ? AnnouncementRecurrence.NONE : recurrence;
        this.anchor = anchor;
        this.endsAt = endsAt;
    }

    /** Có lặp lại hay không. */
    public boolean repeats() {
        return recurrence != AnnouncementRecurrence.NONE && anchor != null;
    }

    /** Thời điểm lần gửi thứ {@code index} (0 = lần đầu); null nếu không lặp hoặc đã qua ngày kết thúc. */
    public Instant occurrence(long index) {
        if (!repeats()) return null;
        ZonedDateTime start = anchor.atZone(VIETNAM);
        ZonedDateTime value = switch (recurrence) {
            case DAILY -> start.plusDays(index);
            case WEEKLY -> start.plusWeeks(index);
            case MONTHLY -> start.plusMonths(index);
            case YEARLY -> start.plusYears(index);
            case NONE -> start;
        };
        Instant result = value.toInstant();
        return endsAt != null && result.isAfter(endsAt) ? null : result;
    }
}
