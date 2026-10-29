package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityEventWriter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;

class RedisReadRateLimiterTests {
    @Test
    void connectionFailureIs503AndRecordedAsDependencyFailureInsteadOfQuotaExhaustion() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("isolated test failure"));
        var metrics = new SimpleMeterRegistry();
        try {
            var limiter = new RedisReadRateLimiter(redis, new ReadRateLimitProperties(), metrics,
                    mock(ObservabilityEventWriter.class));
            var error = assertThrows(ApiException.class, () -> limiter.acquire("id", "POST", "rooms", 5, 2));
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
            assertEquals("READ_RATE_LIMIT_UNAVAILABLE", error.getCode());
            assertEquals(1, metrics.get("read_rate_limit.requests").tag("outcome", "unavailable").counter().count());
        } finally {
            metrics.close();
        }
    }
}
