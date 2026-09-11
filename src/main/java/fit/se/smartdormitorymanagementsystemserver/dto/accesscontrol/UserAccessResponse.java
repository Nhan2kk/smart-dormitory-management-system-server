package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.OffsetDateTime;
import java.util.Set;

public record UserAccessResponse(
        String id,
        String username,
        String fullName,
        String email,
        String role,
        boolean active,
        Set<String> permissionCodes,
        OffsetDateTime createdAt) {
    public static UserAccessResponse from(User user, Set<String> permissionCodes) {
        return new UserAccessResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().name(),
                user.isActive(),
                permissionCodes,
                user.getCreatedAt());
    }
}
