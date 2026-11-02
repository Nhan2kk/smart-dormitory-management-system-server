package fit.se.smartdormitorymanagementsystemserver.observability;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Cấu hình giám sát ({@code app.observability.*}): môi trường, thời gian lưu, địa chỉ bộ thu log. */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.observability")
public class ObservabilityProperties {
    private boolean enabled = true;
    @NotBlank @Size(max = 100) private String environment = "local";
    @NotBlank @Size(max = 100) private String instance = "backend";
    @Min(1) @Max(30) private int retentionDays = 7;
    @Min(16) @Max(10000) private int queueCapacity = 2048;
    @Min(1) @Max(500) private int batchSize = 200;
    @Min(100) @Max(10000) private long flushIntervalMillis = 1000;
    @Min(1) @Max(60) private int aggregationSeconds = 10;
    private String collectorStatusUrl = "http://localhost:24220/api/plugins.json";
}
