package fit.se.smartdormitorymanagementsystemserver.dto.common;

import jakarta.validation.constraints.NotBlank;

/** Body chỉ chứa id đối tượng cần thao tác. */
public record IdRequest(@NotBlank String id) {}
