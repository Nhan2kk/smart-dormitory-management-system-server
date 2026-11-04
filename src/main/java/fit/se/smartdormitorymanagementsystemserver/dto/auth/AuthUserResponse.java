package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Set;

/** Tài khoản đang đăng nhập kèm vai trò và quyền. */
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
        Set<String> permissions,
        boolean active,
        OffsetDateTime createdAt,
        String avatarUrl) {

    /** Tạo dữ liệu trả về từ tài khoản và tập quyền hiệu lực. */
    public static AuthUserResponse from(User user, Set<String> permissions) {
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
                permissions,
                user.isActive(),
                user.getCreatedAt(),
                user.getAvatarUrl());
    }
}
