package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code client}: "mobile" cho app di động (phiên 30 ngày); bỏ trống / "web" là web (phiên 8 giờ). */
public record AuthLoginRequest(
        @NotBlank(message = "username is required") String username,
        @NotBlank(message = "password is required") String password,
        @Size(max = 20) String client) {
}