package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;

public record PermissionResponse(String code, String group, String name, String description) {
    public static PermissionResponse from(PermissionCatalog.Definition definition) {
        return new PermissionResponse(
                definition.code(), definition.group(), definition.name(), definition.description());
    }
}
