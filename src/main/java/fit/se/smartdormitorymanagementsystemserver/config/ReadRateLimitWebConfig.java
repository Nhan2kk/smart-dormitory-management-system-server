package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimitInterceptor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Đăng ký bộ giới hạn tần suất đọc và kiểm tra khóa {@code @ReadRateLimit} không bị trùng. */
@Configuration(proxyBeanMethods = false)
public class ReadRateLimitWebConfig implements WebMvcConfigurer, SmartInitializingSingleton {
    private final ReadRateLimitInterceptor interceptor;
    private final ApplicationContext context;

    /** Tạo cấu hình dùng interceptor giới hạn tần suất và application context. */
    public ReadRateLimitWebConfig(ReadRateLimitInterceptor interceptor, ApplicationContext context) {
        this.interceptor = interceptor;
        this.context = context;
    }

    /** Gắn interceptor giới hạn tần suất vào mọi request. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor);
    }

    /** Khi khởi động: báo lỗi nếu hai API dùng cùng khóa {@code @ReadRateLimit} (tránh dùng chung hạn mức). */
    @Override
    public void afterSingletonsInstantiated() {
        Map<String, Method> keys = new HashMap<>();
        context.getBeansOfType(RequestMappingHandlerMapping.class).values().forEach(mapping ->
                mapping.getHandlerMethods().values().forEach(handler -> {
                    ReadRateLimit policy = handler.getMethodAnnotation(ReadRateLimit.class);
                    if (policy == null) return;
                    if (!policy.key().matches("[a-zA-Z0-9._-]{1,120}")
                            || policy.maxRequests() < 1 || policy.windowSeconds() < 1) {
                        throw new IllegalStateException("Invalid @ReadRateLimit on " + handler);
                    }
                    Method previous = keys.putIfAbsent(policy.key(), handler.getMethod());
                    if (previous != null && !previous.equals(handler.getMethod())) {
                        throw new IllegalStateException("Duplicate @ReadRateLimit key: " + policy.key());
                    }
                }));
    }
}
