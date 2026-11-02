package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import jakarta.validation.constraints.NotBlank;

/** Id sự cố IoT cần xem. */
public record IotIncidentDetailsRequest(@NotBlank String id) {}
