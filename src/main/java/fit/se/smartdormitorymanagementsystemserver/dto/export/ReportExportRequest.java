package fit.se.smartdormitorymanagementsystemserver.dto.export;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;

/** Values are literals, never Excel formulas. Column order is exactly the request order. */
public record ReportExportRequest(
        @NotBlank @Size(max=200) String title,
        @Size(max=200) String unit,
        @Size(max=100) String reportCode,
        @Size(max=200) String period,
        @Size(max=7) String accentColor,
        @NotEmpty @Size(max=64) List<@NotNull @Valid Column> columns,
        @NotNull @Size(max=50000) List<Map<String, Object>> rows) {
    public record Column(@NotBlank @Size(max=100) String key,
                         @NotBlank @Size(max=150) String label,
                         @Min(6) @Max(80) Integer width,
                         @Pattern(regexp="text|number|date") String type) {}
}
