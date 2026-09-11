package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PermissionService {
    private final RolePermissionRepository repository;

    public PermissionService(RolePermissionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Set<String> getEffectivePermissions(UserRole role) {
        if (role == UserRole.ADMIN) return Set.of("*");
        if (role == UserRole.STUDENT) return Set.of();

        Set<String> codes = repository.findByRole(role).stream()
                .map(RolePermission::getPermissionCode)
                .filter(PermissionCatalog.ALL_CODES::contains)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        return PermissionCatalog.orderedCodes(codes);
    }
}
