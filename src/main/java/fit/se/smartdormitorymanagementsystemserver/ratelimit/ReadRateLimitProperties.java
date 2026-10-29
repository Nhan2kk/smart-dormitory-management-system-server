package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.rate-limit")
public class ReadRateLimitProperties {
    private boolean enabled = true;

    @Pattern(regexp = "[a-zA-Z0-9:_-]{1,100}")
    private String keyPrefix = "sdms:local:read-rate-limit:v1:";
}
