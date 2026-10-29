package fit.se.smartdormitorymanagementsystemserver.dto.observability;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class ObservabilityDtos {
    private ObservabilityDtos() {}

    public record Search(
            Instant from, Instant to,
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

    public record RateLimitEvent(
            String id, Instant occurredAt, Instant lastOccurredAt, String environment, String instance,
            String eventType, String apiKey, String httpMethod, String route, String userId,
            long count, long retryAfterSeconds, String requestId, String message) {}

    public record RedisLog(
            String id, Instant occurredAt, String environment, String instance,
            String level, String source, String message) {}

    public record SourceStatus(String status, Instant checkedAt, String message) {}

    public record Status(
            Instant checkedAt, boolean enabled, boolean rateLimitEnabled, String environment, String instance,
            int retentionDays, SourceStatus redis, SourceStatus storage, SourceStatus collector,
            boolean indexesReady, int queuedEvents, long droppedEvents,
            Instant lastRateLimitEventAt, Instant lastRedisLogAt) {}
}
