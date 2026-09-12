package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import java.util.Set;

public record RoleAccessResponse(
        String role,
        String name,
        Set<String> permissionCodes,
        Set<String> availablePermissionCodes,
        boolean editable) {}
