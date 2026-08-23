package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record AuthUserResponse(
        String id,
        String username,
        String fullName,
        String email,
        String phone,
        String address,
        String gender,
        LocalDate birthDate,
        String role,
        boolean active,
        OffsetDateTime createdAt) {

    public static AuthUserResponse from(User user) {
        return new AuthUserResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getAddress(),
                user.getGender(),
                user.getBirthDate(),
                user.getRole().name(),
                user.isActive(),
                user.getCreatedAt());
    }
}
