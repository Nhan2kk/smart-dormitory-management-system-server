package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import java.util.Set;

/** Một vai trò kèm các quyền đang được cấp. */
public record RoleAccessResponse(
        String role,
        String name,
        Set<String> permissionCodes,
        Set<String> availablePermissionCodes,
        boolean editable) {}
