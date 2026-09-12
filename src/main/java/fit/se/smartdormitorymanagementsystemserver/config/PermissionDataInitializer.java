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
    private static final String SYSTEM_ACTOR = "SYSTEM";
    private static final String EMPLOYEE_CONFIGURATION_ID = "RBAC_V1";
    private static final String STUDENT_CONFIGURATION_ID = "RBAC_STUDENT_V1";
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
        initializeRole(EMPLOYEE_CONFIGURATION_ID, UserRole.EMPLOYEE, PermissionCatalog.DEFAULT_EMPLOYEE_CODES);
        initializeRole(STUDENT_CONFIGURATION_ID, UserRole.STUDENT, PermissionCatalog.STUDENT_ASSIGNABLE_CODES);
    }

    private void initializeRole(String configurationId, UserRole role, java.util.Set<String> codes) {
        if (configurationRepository.existsById(configurationId)) return;
        codes.forEach(code -> {
            RolePermission permission = new RolePermission();
            permission.setRole(role);
            permission.setPermissionCode(code);
            permission.setGrantedBy(SYSTEM_ACTOR);
            repository.save(permission);
        });
        PermissionConfiguration configuration = new PermissionConfiguration();
        configuration.setId(configurationId);
        configurationRepository.save(configuration);
    }
}
