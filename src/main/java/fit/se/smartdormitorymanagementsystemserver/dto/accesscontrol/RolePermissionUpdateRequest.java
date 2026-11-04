package fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol;

import jakarta.validation.constraints.NotNull;
import java.util.Set;

/**
 * Danh sách mã quyền mới của một vai trò.
 *
 * @param applyToUsers với vai trò EMPLOYEE: {@code true} (mặc định) thì quyền vừa bật áp dụng cho mọi nhân viên;
 *                     {@code false} thì chỉ bật ở vai trò, không nhân viên nào tự có — admin cấp riêng từng người.
 */
public record RolePermissionUpdateRequest(@NotNull Set<String> permissionCodes, Boolean applyToUsers) {
    public RolePermissionUpdateRequest {
        applyToUsers = applyToUsers == null || applyToUsers;
    }
}
