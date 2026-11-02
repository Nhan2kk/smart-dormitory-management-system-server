package fit.se.smartdormitorymanagementsystemserver.dto.observability;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Các DTO của chức năng giám sát (rate limit, log Redis). */
public final class ObservabilityDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private ObservabilityDtos() {}

    /** Bộ lọc log giám sát (thời gian, loại, API, mức log, phân trang). */
    public record Search(
            Instant from, Instant to,
        /** Bộ lọc mặc định khi client không gửi body (trang đầu, kích thước mặc định). */
            @Min(0) @Max(10000) Integer page,
            @Min(1) @Max(500) Integer size,
            @Size(max = 120) String apiKey,
            @Size(max = 100) String userId,
            @Size(max = 40) String eventType,
            @Size(max = 20) String level,
            @Size(max = 100) String instance,
            @Size(max = 100) String keyword) {
        public static Search defaults() { return new Search(null, null, null, null, null, null, null, null, null, null); }
    }

    /** Một sự kiện giới hạn tần suất. */
    public record RateLimitEvent(
            String id, Instant occurredAt, Instant lastOccurredAt, String environment, String instance,
            String eventType, String apiKey, String httpMethod, String route, String userId,
            long count, long retryAfterSeconds, String requestId, String message) {}

    /** Một dòng log Redis. */
    public record RedisLog(
            String id, Instant occurredAt, String environment, String instance,
            String level, String source, String message) {}

    /** Tình trạng một nguồn giám sát. */
    public record SourceStatus(String status, Instant checkedAt, String message) {}

    /** Tình trạng Redis, kho log và bộ thu log. */
    public record Status(
            Instant checkedAt, boolean enabled, boolean rateLimitEnabled, String environment, String instance,
            int retentionDays, SourceStatus redis, SourceStatus storage, SourceStatus collector,
            boolean indexesReady, int queuedEvents, long droppedEvents,
            Instant lastRateLimitEventAt, Instant lastRedisLogAt) {}
}
