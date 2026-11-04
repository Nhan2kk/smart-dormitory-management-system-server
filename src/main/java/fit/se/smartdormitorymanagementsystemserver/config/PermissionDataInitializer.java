package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.PermissionConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.repository.PermissionConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Khởi tạo quyền mặc định cho vai trò nhân viên và sinh viên khi ứng dụng chạy lần đầu. */
@Component
public class PermissionDataInitializer implements ApplicationRunner {
    private final RolePermissionRepository repository;
    private final PermissionConfigurationRepository configurationRepository;

    /** Tạo bộ khởi tạo dùng repository quyền theo vai trò và cấu hình quyền. */
    public PermissionDataInitializer(
            RolePermissionRepository repository,
            PermissionConfigurationRepository configurationRepository) {
        this.repository = repository;
        this.configurationRepository = configurationRepository;
    }

    /** Bổ sung quyền mặc định còn thiếu cho EMPLOYEE và STUDENT, không ghi đè quyền đã chỉnh. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        initializeRole(UserRole.EMPLOYEE, PermissionCatalog.DEFAULT_EMPLOYEE_CODES);
        initializeRole(UserRole.STUDENT, PermissionCatalog.STUDENT_ASSIGNABLE_CODES);
        // One-time additive upgrade for existing installations, preserving later admin revocations.
        String chatUpgrade = "RBAC_STUDENT_CHAT_V1";
        if (!configurationRepository.existsById(chatUpgrade)) {
            PermissionConfiguration marker = new PermissionConfiguration();
            marker.setId(chatUpgrade);
            configurationRepository.save(marker);
            if (repository.findByRole(UserRole.STUDENT).stream().noneMatch(p ->
                    p.getPermissionCode().equals(fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes.CHAT_USE))) {
                RolePermission permission = new RolePermission();
                permission.setRole(UserRole.STUDENT);
                permission.setPermissionCode(fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes.CHAT_USE);
                permission.setConfiguration(configurationRepository.findById(PermissionCatalog.configurationId(UserRole.STUDENT)).orElseThrow());
                repository.save(permission);
            }
        }
    }

    /** Quyền mặc định do hệ thống cấp: không có người cấp, thuộc bộ cấu hình RBAC của vai trò. */
    private void initializeRole(UserRole role, Set<String> codes) {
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
