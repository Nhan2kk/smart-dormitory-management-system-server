package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

/** Danh sách mã quyền riêng mới của một nhân viên. */
public record UserPermissionUpdateRequest(@NotNull Set<String> permissionCodes) {}
