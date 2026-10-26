package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.models.PermissionConfiguration;
import fit.se.smartdormitorymanagementsystemserver.repository.PermissionConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PermissionDataInitializer implements ApplicationRunner {
    private final RolePermissionRepository repository;
    private final PermissionConfigurationRepository configurationRepository;

    public PermissionDataInitializer(
            RolePermissionRepository repository,
            PermissionConfigurationRepository configurationRepository) {
        this.repository = repository;
        this.configurationRepository = configurationRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        initializeRole(UserRole.EMPLOYEE, PermissionCatalog.DEFAULT_EMPLOYEE_CODES);
        initializeRole(UserRole.STUDENT, PermissionCatalog.STUDENT_ASSIGNABLE_CODES);
    }

    /** Quyền mặc định do hệ thống cấp: không có người cấp, thuộc bộ cấu hình RBAC của vai trò. */
    private void initializeRole(UserRole role, java.util.Set<String> codes) {
        String configurationId = PermissionCatalog.configurationId(role);
        if (configurationRepository.existsById(configurationId)) return;
        PermissionConfiguration configuration = new PermissionConfiguration();
        configuration.setId(configurationId);
        configuration = configurationRepository.save(configuration);
        for (String code : codes) {
            RolePermission permission = new RolePermission();
            permission.setRole(role);
            permission.setPermissionCode(code);
            permission.setConfiguration(configuration);
            repository.save(permission);
        }
    }
}
