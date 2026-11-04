package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.UserPermission;
import fit.se.smartdormitorymanagementsystemserver.models.UserPermissionConfiguration;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Admin chọn: quyền vừa bật ở vai trò EMPLOYEE áp dụng cho tất cả nhân viên hay chỉ bật ở vai trò. */
class AccessControlRoleScopeTest {
    private final EntityManager entityManager = mock(EntityManager.class);
    private final RolePermissionRepository roles = mock(RolePermissionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserPermissionRepository userPermissions = mock(UserPermissionRepository.class);
    private final UserPermissionConfigurationRepository configurations = mock(UserPermissionConfigurationRepository.class);
    private final CurrentUserService current = mock(CurrentUserService.class);
    private final PermissionService permissions = mock(PermissionService.class);
    private final AccessControlService service = new AccessControlService(entityManager, roles,
            mock(AuditLogService.class), users, userPermissions, configurations, current, permissions,
            mock(BusinessNotifier.class));

    private final Set<String> before = Set.of(PermissionCodes.STUDENT_READ);
    private final Set<String> requested = Set.of(PermissionCodes.STUDENT_READ, PermissionCodes.CHAT_READ);
    private Employee withoutConfig;
    private Employee withConfig;

    @BeforeEach
    void setUp() {
        User admin = new User();
        admin.setId("admin");
        admin.setRole(UserRole.ADMIN);
        when(current.requireCurrentUser()).thenReturn(admin);
        when(permissions.getEffectivePermissions(UserRole.EMPLOYEE)).thenReturn(before);
        when(userPermissions.findAll()).thenReturn(List.of());
        withoutConfig = employee("plain");
        withConfig = employee("custom");
        when(users.findByRole(UserRole.EMPLOYEE)).thenReturn(List.of(withoutConfig, withConfig));
        when(configurations.existsById("plain")).thenReturn(false);
        when(configurations.existsById("custom")).thenReturn(true);
        when(configurations.findById("custom")).thenReturn(Optional.of(new UserPermissionConfiguration()));
        when(permissions.getEffectivePermissions(withConfig)).thenReturn(Set.of(PermissionCodes.STUDENT_READ));
    }

    @Test
    void roleOnlyFreezesEmployeesWithoutConfigSoNobodyGetsTheNewPermission() {
        service.updateRolePermissions(UserRole.EMPLOYEE, requested, false);

        assertEquals(Set.of(PermissionCodes.STUDENT_READ), savedCodesFor("plain"));
        verify(entityManager).persist(any(UserPermissionConfiguration.class));
        verify(userPermissions, never()).deleteByUser_Id("custom");
    }

    @Test
    void applyToAllAddsTheNewPermissionToEmployeesWithIndividualConfig() {
        service.updateRolePermissions(UserRole.EMPLOYEE, requested, true);

        assertEquals(requested, savedCodesFor("custom"));
        verify(userPermissions, never()).deleteByUser_Id("plain");
    }

    private Set<String> savedCodesFor(String userId) {
        ArgumentCaptor<UserPermission> saved = ArgumentCaptor.forClass(UserPermission.class);
        verify(userPermissions, atLeastOnce()).save(saved.capture());
        return saved.getAllValues().stream()
                .filter(permission -> permission.getUser().getId().equals(userId))
                .map(UserPermission::getPermissionCode)
                .collect(Collectors.toSet());
    }

    private static Employee employee(String id) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setRole(UserRole.EMPLOYEE);
        return employee;
    }
}
