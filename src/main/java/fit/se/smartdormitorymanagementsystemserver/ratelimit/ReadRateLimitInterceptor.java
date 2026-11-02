package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.security.AuthenticatedUserPrincipal;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** Kiểm tra giới hạn tần suất cho các API có {@code @ReadRateLimit}. */
@Component
public class ReadRateLimitInterceptor implements HandlerInterceptor {
    private static final String CHECKED = ReadRateLimitInterceptor.class.getName() + ".checked";
    private final RedisReadRateLimiter limiter;
    private final ReadRateLimitProperties properties;

    /** Tạo interceptor dùng bộ đếm Redis và cấu hình giới hạn. */
    public ReadRateLimitInterceptor(RedisReadRateLimiter limiter, ReadRateLimitProperties properties) {
        this.limiter = limiter;
        this.properties = properties;
    }

    /** Đếm lượt gọi theo người dùng/API; vượt hạn mức thì chặn bằng lỗi 429 (không ghi vào kho log). */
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
        response.setHeader("X-Request-ID", UUID.randomUUID().toString());
        long retryMillis = limiter.acquire(principal.userId(), request.getMethod(), policy.key(),
                policy.maxRequests(), policy.windowSeconds());
        if (retryMillis > 0) {
            throw new ReadRateLimitExceededException(Math.max(1, (retryMillis + 999) / 1000));
        }
        return true;
    }
}
