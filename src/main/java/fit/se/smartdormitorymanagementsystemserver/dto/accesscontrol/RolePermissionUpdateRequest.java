package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

/** Danh sách mã quyền mới của một vai trò. */
public record RolePermissionUpdateRequest(@NotNull Set<String> permissionCodes) {}
