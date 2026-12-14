package fit.se.smartdormitorymanagementsystemserver.service.stayterm;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.data.jpa.domain.Specification;

/**
 * Khoảng ngày của một kỳ lưu trú dùng để lọc danh sách quản lý. Ngày bắt đầu và kết thúc tính theo giờ Việt Nam,
 * cả hai đầu đều thuộc kỳ. Vì các kỳ không chồng ngày nên mỗi mốc thời gian thuộc tối đa một kỳ.
 */
public final class StayTermWindow {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final LocalDate startDate;
    private final LocalDate endDate;

    /** Tạo khoảng từ ngày bắt đầu tới ngày kết thúc kỳ (tính cả hai đầu). */
    public StayTermWindow(LocalDate startDate, LocalDate endDate) {
        this.startDate = startDate;
        this.endDate = endDate;
    }

    /** Ngày bắt đầu kỳ. */
    public LocalDate startDate() {
        return startDate;
    }

    /** Ngày kết thúc kỳ. */
    public LocalDate endDate() {
        return endDate;
    }

    /** 00:00 ngày bắt đầu kỳ (giờ Việt Nam). */
    public OffsetDateTime startAt() {
        return startDate.atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
    }

    /** 00:00 ngày sau ngày kết thúc kỳ (giờ Việt Nam), mốc đầu tiên không còn thuộc kỳ. */
    public OffsetDateTime endExclusiveAt() {
        return endDate.plusDays(1).atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
    }

    /** Thời điểm {@code at} có thuộc kỳ không; null thì không thuộc. */
    public boolean contains(Instant at) {
        return at != null && !at.isBefore(startAt().toInstant()) && at.isBefore(endExclusiveAt().toInstant());
    }

    /** Điều kiện: trường thời điểm (OffsetDateTime) {@code dottedPath} rơi vào kỳ. */
    public <T> Specification<T> containsDateTime(String dottedPath) {
        return (root, query, cb) -> {
            Path<OffsetDateTime> path = path(root, dottedPath);
            return cb.and(cb.greaterThanOrEqualTo(path, startAt()), cb.lessThan(path, endExclusiveAt()));
        };
    }

    /** Điều kiện: trường ngày (LocalDate) {@code dottedPath} rơi vào kỳ. */
    public <T> Specification<T> containsDate(String dottedPath) {
        return (root, query, cb) -> {
            Path<LocalDate> path = path(root, dottedPath);
            return cb.between(path, startDate, endDate);
        };
    }

    /** Lấy trường theo đường dẫn có dấu chấm, vd "bed.room.code". */
    private static <Y> Path<Y> path(Root<?> root, String dottedPath) {
        Path<?> current = root;
        for (String part : dottedPath.split("\\.")) {
            current = current.get(part);
        }
        @SuppressWarnings("unchecked")
        Path<Y> typed = (Path<Y>) current;
        return typed;
    }
}
