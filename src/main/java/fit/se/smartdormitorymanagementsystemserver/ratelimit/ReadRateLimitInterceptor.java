package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityEventWriter;
import fit.se.smartdormitorymanagementsystemserver.security.AuthenticatedUserPrincipal;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/** Kiểm tra giới hạn tần suất cho các API có {@code @ReadRateLimit}. */
@Component
public class ReadRateLimitInterceptor implements HandlerInterceptor {
    private static final String CHECKED = ReadRateLimitInterceptor.class.getName() + ".checked";
    private final RedisReadRateLimiter limiter;
    private final ReadRateLimitProperties properties;
    private final ObservabilityEventWriter events;

    /** Tạo interceptor dùng bộ đếm Redis, cấu hình và bộ ghi sự kiện giám sát. */
    public ReadRateLimitInterceptor(RedisReadRateLimiter limiter, ReadRateLimitProperties properties,
            ObservabilityEventWriter events) {
        this.limiter = limiter;
        this.properties = properties;
        this.events = events;
    }

    /** Đếm lượt gọi theo người dùng/API; vượt hạn mức thì ghi sự kiện và chặn bằng lỗi 429. */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!properties.isEnabled() || request.getDispatcherType() != DispatcherType.REQUEST
                || "OPTIONS".equals(request.getMethod()) || request.getAttribute(CHECKED) != null
                || !(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        ReadRateLimit policy = handlerMethod.getMethodAnnotation(ReadRateLimit.class);
        if (policy == null) {
            return true;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUserPrincipal principal)
                || principal.userId() == null || principal.userId().isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập hoặc access token không hợp lệ");
        }
        request.setAttribute(CHECKED, Boolean.TRUE);
        String requestId = UUID.randomUUID().toString();
        response.setHeader("X-Request-ID", requestId);
        long retryMillis = limiter.acquire(principal.userId(), request.getMethod(), policy.key(),
                policy.maxRequests(), policy.windowSeconds());
        if (retryMillis > 0) {
            long retrySeconds = Math.max(1, (retryMillis + 999) / 1000);
            String route = Objects.toString(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE), policy.key());
            events.blocked(principal.userId(), request.getMethod(), policy.key(), route, retrySeconds, requestId);
            throw new ReadRateLimitExceededException(retrySeconds);
        }
        return true;
    }
}
