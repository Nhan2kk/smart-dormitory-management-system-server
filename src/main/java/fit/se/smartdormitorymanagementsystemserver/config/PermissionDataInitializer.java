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
    private static final String CONFIGURATION_ID = "RBAC_V1";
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
        if (configurationRepository.existsById(CONFIGURATION_ID)) return;

        PermissionCatalog.DEFAULT_EMPLOYEE_CODES.forEach(code -> {
            RolePermission permission = new RolePermission();
            permission.setRole(UserRole.EMPLOYEE);
            permission.setPermissionCode(code);
            permission.setGrantedBy(SYSTEM_ACTOR);
            repository.save(permission);
        });
        PermissionConfiguration configuration = new PermissionConfiguration();
        configuration.setId(CONFIGURATION_ID);
        configurationRepository.save(configuration);
    }
}
