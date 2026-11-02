package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityEventWriter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Đếm lượt gọi theo cửa sổ trượt trong Redis (script Lua nguyên tử); Redis lỗi thì cho qua. */
@Service
public class RedisReadRateLimiter {
    private static final Logger LOGGER = LoggerFactory.getLogger(RedisReadRateLimiter.class);
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("redis/read-rate-limit.lua"));
        SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redis;
    private final ReadRateLimitProperties properties;
    private final MeterRegistry metrics;
    private final ObservabilityEventWriter events;
    private final AtomicBoolean unavailable = new AtomicBoolean();

    /** Tạo bộ đếm dùng Redis, cấu hình, bộ đo metric và bộ ghi sự kiện. */
    public RedisReadRateLimiter(
            StringRedisTemplate redis, ReadRateLimitProperties properties, MeterRegistry metrics,
            ObservabilityEventWriter events) {
        this.redis = redis;
        this.properties = properties;
        this.metrics = metrics;
        this.events = events;
    }

    /** Returns zero when admitted, otherwise milliseconds until the oldest accepted request expires. */
    public long acquire(String userId, String method, String apiKey, int maxRequests, int windowSeconds) {
        String key = properties.getKeyPrefix() + userId + ":" + method + ":" + apiKey;
        long startedAt = System.nanoTime();
        try {
            Long retryMillis = redis.execute(SCRIPT, List.of(key),
                    Integer.toString(maxRequests), Long.toString(windowSeconds * 1000L),
                    UUID.randomUUID().toString());
            if (retryMillis == null || retryMillis < 0) {
                throw new IllegalStateException("Redis rate limit script returned an invalid result");
            }
            if (unavailable.compareAndSet(true, false)) {
                LOGGER.info("Redis read rate limiter recovered");
            }
            events.redisAvailability(true, apiKey, method);
            count(apiKey, method, retryMillis == 0 ? "allowed" : "blocked");
            if (retryMillis > 0) {
                LOGGER.debug("Read rate limit blocked apiKey={} method={} retryAfterMillis={}",
                        apiKey, method, retryMillis);
            }
            return retryMillis;
        } catch (DataAccessException | IllegalStateException exception) {
            events.redisAvailability(false, apiKey, method);
            count(apiKey, method, "unavailable");
            if (unavailable.compareAndSet(false, true)) {
                LOGGER.warn("Redis read rate limiter unavailable; protected list APIs return 503", exception);
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Tạm thời không thể kiểm tra hạn mức tải dữ liệu. Vui lòng thử lại sau.",
                    "READ_RATE_LIMIT_UNAVAILABLE", null);
        } finally {
            metrics.timer("read_rate_limit.duration", "api", apiKey, "method", method)
                    .record(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS);
        }
    }

    /** Tăng metric số request theo API, phương thức và kết quả (cho qua/chặn/lỗi). */
    private void count(String apiKey, String method, String outcome) {
        metrics.counter("read_rate_limit.requests", "api", apiKey, "method", method, "outcome", outcome)
                .increment();
    }
}
