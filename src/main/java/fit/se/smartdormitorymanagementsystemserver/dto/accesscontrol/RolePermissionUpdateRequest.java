package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record RolePermissionUpdateRequest(@NotNull Set<String> permissionCodes) {}
