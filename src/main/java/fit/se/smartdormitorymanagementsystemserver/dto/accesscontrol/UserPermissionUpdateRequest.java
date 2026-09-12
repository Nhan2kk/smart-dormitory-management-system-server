package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record UserPermissionUpdateRequest(@NotNull Set<String> permissionCodes) {}
