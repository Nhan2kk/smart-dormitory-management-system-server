package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityMongoStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cấu hình kho MongoDB lưu sự kiện giới hạn tần suất và log Redis. */
@Configuration(proxyBeanMethods = false)
public class ObservabilityConfig {
    /** Kết nối MongoDB cho dữ liệu giám sát; tắt khi {@code app.observability.enabled=false}. */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "app.observability.enabled", havingValue = "true", matchIfMissing = true)
    ObservabilityMongoStore observabilityMongoStore(
            @Value("${spring.mongodb.uri}") String uri) {
        return new ObservabilityMongoStore(uri);
    }
}
