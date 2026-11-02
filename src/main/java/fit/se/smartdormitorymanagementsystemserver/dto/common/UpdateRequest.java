package fit.se.smartdormitorymanagementsystemserver.dto.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Body cập nhật: id đối tượng và dữ liệu mới. */
public record UpdateRequest<T>(@NotBlank String id, @NotNull @Valid T data) {}
