package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tính quyền hiệu lực theo vai trò và theo cấu hình riêng của từng nhân viên. */
@Service
public class PermissionService {
    private final RolePermissionRepository repository;
    private final UserPermissionRepository userPermissionRepository;
    private final UserPermissionConfigurationRepository userPermissionConfigurationRepository;

    /** Tạo dịch vụ quyền. */
    public PermissionService(
            RolePermissionRepository repository,
            UserPermissionRepository userPermissionRepository,
            UserPermissionConfigurationRepository userPermissionConfigurationRepository) {
        this.repository = repository;
        this.userPermissionRepository = userPermissionRepository;
        this.userPermissionConfigurationRepository = userPermissionConfigurationRepository;
    }

    /** Mã quyền của vai trò theo thứ tự danh mục; quản trị viên có mọi quyền ("*"). */
    @Transactional(readOnly = true)
    public Set<String> getEffectivePermissions(UserRole role) {
        if (role == UserRole.ADMIN) return Set.of("*");

        Set<String> codes = repository.findByRole(role).stream()
                .map(RolePermission::getPermissionCode)
                .filter(PermissionCatalog.ALL_CODES::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return PermissionCatalog.orderedCodes(codes);
    }

    /** Mã quyền hiệu lực của người dùng: nhân viên có cấu hình riêng thì dùng quyền riêng, ngược lại theo vai trò. */
    @Transactional(readOnly = true)
    public Set<String> getEffectivePermissions(User user) {
        if (user.getRole() != UserRole.EMPLOYEE
                || !userPermissionConfigurationRepository.existsById(user.getId())) {
            return getEffectivePermissions(user.getRole());
        }

        Set<String> rolePermissions = getEffectivePermissions(UserRole.EMPLOYEE);
        Set<String> individualPermissions = userPermissionRepository.findByUser_Id(user.getId()).stream()
                .map(permission -> permission.getPermissionCode())
                .filter(rolePermissions::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return PermissionCatalog.orderedCodes(individualPermissions);
    }
}
