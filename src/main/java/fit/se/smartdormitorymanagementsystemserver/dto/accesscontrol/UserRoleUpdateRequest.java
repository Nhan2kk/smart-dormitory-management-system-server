package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import jakarta.validation.constraints.NotNull;

/** Vai trò mới của tài khoản. */
public record UserRoleUpdateRequest(@NotNull UserRole role) {}
