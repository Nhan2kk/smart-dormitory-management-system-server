package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotNull;

/** Xác nhận hoàn tất nhận phòng (có chữ ký, ghi chú). */
public record CheckInSubmitRequest(@NotNull(message = "hasSignature không được để trống") Boolean hasSignature) {}
