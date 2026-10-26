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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PermissionService {
    private final RolePermissionRepository repository;
    private final UserPermissionRepository userPermissionRepository;
    private final UserPermissionConfigurationRepository userPermissionConfigurationRepository;

    public PermissionService(
            RolePermissionRepository repository,
            UserPermissionRepository userPermissionRepository,
            UserPermissionConfigurationRepository userPermissionConfigurationRepository) {
        this.repository = repository;
        this.userPermissionRepository = userPermissionRepository;
        this.userPermissionConfigurationRepository = userPermissionConfigurationRepository;
    }

    @Transactional(readOnly = true)
    public Set<String> getEffectivePermissions(UserRole role) {
        if (role == UserRole.ADMIN) return Set.of("*");

        Set<String> codes = repository.findByRole(role).stream()
                .map(RolePermission::getPermissionCode)
                .filter(PermissionCatalog.ALL_CODES::contains)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        return PermissionCatalog.orderedCodes(codes);
    }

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
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        return PermissionCatalog.orderedCodes(individualPermissions);
    }
}
