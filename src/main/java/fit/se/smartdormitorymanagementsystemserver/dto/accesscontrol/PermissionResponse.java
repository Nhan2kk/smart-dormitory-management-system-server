package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;

/** Một quyền trong danh mục: mã, nhóm, tên, mô tả. */
public record PermissionResponse(String code, String group, String name, String description) {
    /** Tạo dữ liệu trả về từ PermissionCatalog.Definition. */
    public static PermissionResponse from(PermissionCatalog.Definition definition) {
        return new PermissionResponse(
                definition.code(), definition.group(), definition.name(), definition.description());
    }
}
