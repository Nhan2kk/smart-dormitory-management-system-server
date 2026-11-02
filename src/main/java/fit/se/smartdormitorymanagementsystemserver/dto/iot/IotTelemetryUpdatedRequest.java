package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** IoT báo các phòng vừa có số đo giờ mới; {@code recordedAt} là mốc cuối của giờ đo mới nhất. */
public record IotTelemetryUpdatedRequest(
        @NotEmpty @Size(max = 2000) List<@Valid Room> rooms) {

    /** Phòng vừa có số đo giờ mới. */
    public record Room(@NotBlank String roomCode, @NotNull Instant recordedAt) {}
}
