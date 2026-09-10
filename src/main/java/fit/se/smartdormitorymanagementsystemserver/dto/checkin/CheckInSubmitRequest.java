package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotNull;

public record CheckInSubmitRequest(@NotNull(message = "hasSignature không được để trống") Boolean hasSignature) {}
