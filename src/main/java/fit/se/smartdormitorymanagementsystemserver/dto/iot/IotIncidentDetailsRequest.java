package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import jakarta.validation.constraints.NotBlank;

public record IotIncidentDetailsRequest(@NotBlank String id) {}
