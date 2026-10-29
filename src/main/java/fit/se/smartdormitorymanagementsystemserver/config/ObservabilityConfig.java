package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityMongoStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ObservabilityConfig {
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "app.observability.enabled", havingValue = "true", matchIfMissing = true)
    ObservabilityMongoStore observabilityMongoStore(
            @Value("${spring.mongodb.uri}") String uri) {
        return new ObservabilityMongoStore(uri);
    }
}
