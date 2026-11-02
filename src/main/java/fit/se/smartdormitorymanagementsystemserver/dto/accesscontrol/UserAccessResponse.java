package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.OffsetDateTime;
import java.util.Set;

/** Tài khoản kèm vai trò, trạng thái và các quyền hiệu lực. */
public record UserAccessResponse(
        String id,
        String username,
        String fullName,
        String email,
        String role,
        boolean active,
        Set<String> permissionCodes,
        OffsetDateTime createdAt) {
    /** Tạo dữ liệu trả về từ tài khoản và tập mã quyền hiệu lực. */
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
