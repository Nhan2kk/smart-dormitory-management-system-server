package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.PermissionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RoleAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.EmployeeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.models.PermissionConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.UserPermission;
import fit.se.smartdormitorymanagementsystemserver.models.UserPermissionConfiguration;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserPermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý phân quyền: quyền theo vai trò, vai trò/trạng thái tài khoản và quyền riêng của nhân viên. */
@Service
public class AccessControlService {
    private final EntityManager entityManager;
    private final RolePermissionRepository rolePermissionRepository;
    private final AuditLogService auditLogService;
    private final UserRepository userRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final UserPermissionConfigurationRepository userPermissionConfigurationRepository;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;
    private final BusinessNotifier notifier;

    /** Tạo dịch vụ phân quyền. */
    public AccessControlService(EntityManager entityManager,
            RolePermissionRepository rolePermissionRepository,
            AuditLogService auditLogService,
            UserRepository userRepository,
            UserPermissionRepository userPermissionRepository,
            UserPermissionConfigurationRepository userPermissionConfigurationRepository,
            CurrentUserService currentUserService,
            PermissionService permissionService,
            BusinessNotifier notifier) {
        this.entityManager = entityManager;
        this.rolePermissionRepository = rolePermissionRepository;
        this.auditLogService = auditLogService;
        this.userRepository = userRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.userPermissionConfigurationRepository = userPermissionConfigurationRepository;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
        this.notifier = notifier;
    }

    /** Danh mục toàn bộ quyền. */
    @Transactional(readOnly = true)
    public List<PermissionResponse> getPermissions() {
        return PermissionCatalog.ALL.stream().map(PermissionResponse::from).toList();
    }

    /** Mọi vai trò kèm quyền đang cấp. */
    @Transactional(readOnly = true)
    public List<RoleAccessResponse> getRoles() {
        return Arrays.stream(UserRole.values()).map(this::toRoleResponse).toList();
    }

    /** Tài khoản sinh viên chưa xóa kèm quyền hiệu lực. */
    @Transactional(readOnly = true)
    public List<UserAccessResponse> getStudentUsers() {
        return toUserResponses(userRepository.findByRole(UserRole.STUDENT));
    }

    /** Tài khoản quản trị và nhân viên chưa xóa kèm quyền hiệu lực. */
    @Transactional(readOnly = true)
    public List<UserAccessResponse> getEmployeeUsers() {
        return toUserResponses(userRepository.findByRoleIn(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)));
    }

    /** Chuyển danh sách tài khoản (bỏ tài khoản đã xóa) thành dữ liệu trả về kèm quyền. */
    private List<UserAccessResponse> toUserResponses(List<User> users) {
        return users.stream()
                .filter(user -> user.getDeletedAt() == null)
                .map(user -> UserAccessResponse.from(
                        user, permissionService.getEffectivePermissions(user)))
                .toList();
    }

    /** Thay quyền của vai trò và áp dụng quyền mới cho mọi người thuộc vai trò (hành vi mặc định). */
    @Transactional
    public RoleAccessResponse updateRolePermissions(UserRole role, Set<String> requestedCodes) {
        return updateRolePermissions(role, requestedCodes, true);
    }

    /**
     * Thay quyền của vai trò (không sửa được ADMIN); ghi người cấp, nhật ký và báo cho người dùng của vai trò.
     * Với EMPLOYEE, {@code applyToUsers=false} nghĩa là quyền vừa bật chỉ "cho phép" ở vai trò:
     * không nhân viên nào tự có, admin cấp riêng từng người sau.
     */
    @Transactional
    public RoleAccessResponse updateRolePermissions(UserRole role, Set<String> requestedCodes, boolean applyToUsers) {
        if (role == UserRole.ADMIN) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Quyền của vai trò quản trị viên không thể thay đổi");
        }
        Set<String> assignableCodes = PermissionCatalog.assignableCodes(role);
        if (!assignableCodes.containsAll(requestedCodes)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách chứa quyền không phù hợp với vai trò");
        }
        if (requestedCodes.contains("*")
                || requestedCodes.contains(PermissionCodes.ACCESS_CONTROL_MANAGE)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể cấp quyền quản trị hệ thống cho nhân viên");
        }

        Set<String> before = permissionService.getEffectivePermissions(role);
        User actor = currentUserService.requireCurrentUser();
        PermissionConfiguration configuration =
                entityManager.find(PermissionConfiguration.class, PermissionCatalog.configurationId(role));
        rolePermissionRepository.deleteByRole(role);
        rolePermissionRepository.flush();
        PermissionCatalog.orderedCodes(requestedCodes).forEach(code -> {
            RolePermission permission = new RolePermission();
            permission.setRole(role);
            permission.setPermissionCode(code);
            permission.setGrantedBy(actor);
            permission.setConfiguration(configuration);
            rolePermissionRepository.save(permission);
        });
        if (role == UserRole.EMPLOYEE) {
            List<UserPermission> permissionsOutsideRole = userPermissionRepository.findAll().stream()
                    .filter(permission -> !requestedCodes.contains(permission.getPermissionCode()))
                    .toList();
            userPermissionRepository.deleteAllInBatch(permissionsOutsideRole);
        }
        Set<String> grantedPermissions = difference(requestedCodes, before);
        Set<String> revokedPermissions = difference(before, requestedCodes);
        if (role == UserRole.EMPLOYEE && !grantedPermissions.isEmpty()) {
            distributeGrantedEmployeePermissions(before, requestedCodes, grantedPermissions, applyToUsers, actor);
        }
        if (!grantedPermissions.isEmpty() || !revokedPermissions.isEmpty()) {
            notifier.users("RBAC:ROLE:" + role + ":" + UUID.randomUUID(),
                    userRepository.findByRole(role).stream().map(User::getId).toList(),
                    "Quyền truy cập đã thay đổi", "Quyền của vai trò " + roleDisplayName(role) + " đã được cập nhật.",
                    NotifyKind.SYSTEM, NotificationPriority.IMPORTANT, "/preferences");
        }
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.ACCESS_CONTROL_CATEGORY,
                "CAP_NHAT_QUYEN_VAI_TRO",
                "Cập nhật quyền của vai trò " + roleDisplayName(role),
                "ROLE",
                role.name(),
                roleDisplayName(role),
                before,
                requestedCodes,
                actor,
                Map.of(
                        "grantedPermissions", grantedPermissions,
                        "revokedPermissions", revokedPermissions));
        return toRoleResponse(role);
    }

    /** Đổi vai trò tài khoản; không cho bỏ quản trị viên cuối cùng hay đổi giữa sinh viên và nhân viên. */
    @Transactional
    public UserAccessResponse updateUserRole(String userId, UserRole newRole) {
        userRepository.lockActiveAdmins();
        User actor = currentUserService.requireCurrentUser();
        User target = requireUser(userId);
        if (target.getRole() == UserRole.STUDENT) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Không thể thay đổi vai trò của từng sinh viên. "
                            + "Chỉ được phân quyền chung theo vai trò STUDENT hoặc khóa tài khoản sinh viên.");
        }
        preventIncompatibleProfileRoleChange(target, newRole);
        preventLastAdminChange(target, newRole, target.isActive());
        UserRole before = target.getRole();
        if (before != newRole) {
            userPermissionRepository.deleteByUser_Id(userId);
            userPermissionConfigurationRepository.deleteById(userId);
        }
        target.setRole(newRole);
        userRepository.save(target);
        if (before != newRole) notifyUser(target, "Vai trò đã thay đổi", "Vai trò tài khoản của bạn đã được cập nhật.");
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.ACCESS_CONTROL_CATEGORY,
                "DOI_VAI_TRO",
                "Thay đổi vai trò người dùng",
                "USER",
                userId,
                target.getFullName(),
                Map.of("role", before.name()),
                Map.of("role", newRole.name()),
                actor,
                Map.of("username", target.getUsername()));
        return UserAccessResponse.from(target, permissionService.getEffectivePermissions(target));
    }

    /** Thay quyền riêng của nhân viên (chỉ trong các quyền được phép gán), ghi nhật ký và báo cho nhân viên. */
    @Transactional
    public UserAccessResponse updateEmployeePermissions(String userId, Set<String> requestedCodes) {
        User actor = currentUserService.requireCurrentUser();
        User target = requireUser(userId);
        if (target.getRole() != UserRole.EMPLOYEE) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Chỉ được phân quyền riêng cho tài khoản có vai trò EMPLOYEE");
        }

        Set<String> rolePermissions = permissionService.getEffectivePermissions(UserRole.EMPLOYEE);
        if (!rolePermissions.containsAll(requestedCodes)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Quyền riêng của nhân viên phải nằm trong phạm vi quyền của vai trò EMPLOYEE");
        }

        Set<String> before = permissionService.getEffectivePermissions(target);
        replaceIndividualPermissions(target, requestedCodes, actor);

        Set<String> effectivePermissions = PermissionCatalog.orderedCodes(requestedCodes);
        if (!before.equals(effectivePermissions)) {
            notifyUser(target, "Quyền truy cập đã thay đổi", "Quyền riêng của tài khoản bạn đã được cập nhật.");
        }
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.ACCESS_CONTROL_CATEGORY,
                "CAP_NHAT_QUYEN_NHAN_VIEN",
                "Cập nhật quyền riêng của nhân viên",
                "USER",
                userId,
                target.getFullName(),
                before,
                effectivePermissions,
                actor,
                Map.of(
                        "username", target.getUsername(),
                        "grantedPermissions", difference(effectivePermissions, before),
                        "revokedPermissions", difference(before, effectivePermissions)));
        return UserAccessResponse.from(target, effectivePermissions);
    }

    /**
     * Phân phối quyền vừa bật ở vai trò EMPLOYEE.
     * Áp dụng cho tất cả: nhân viên đã có cấu hình riêng được thêm quyền mới (người chưa có cấu hình tự nhận theo vai trò).
     * Chỉ bật ở vai trò: nhân viên chưa có cấu hình riêng được chốt lại bộ quyền đang có, nên không ai tự nhận quyền mới.
     */
    private void distributeGrantedEmployeePermissions(
            Set<String> before, Set<String> requestedCodes, Set<String> grantedCodes, boolean applyToUsers, User actor) {
        for (User employee : userRepository.findByRole(UserRole.EMPLOYEE)) {
            boolean configured = userPermissionConfigurationRepository.existsById(employee.getId());
            if (applyToUsers && configured) {
                Set<String> codes = new LinkedHashSet<>(permissionService.getEffectivePermissions(employee));
                codes.addAll(grantedCodes);
                replaceIndividualPermissions(employee, codes, actor);
            } else if (!applyToUsers && !configured) {
                Set<String> codes = new LinkedHashSet<>(before);
                codes.retainAll(requestedCodes);
                replaceIndividualPermissions(employee, codes, actor);
            }
        }
    }

    /** Ghi lại toàn bộ quyền riêng của một nhân viên và đánh dấu nhân viên đó có cấu hình riêng. */
    private void replaceIndividualPermissions(User target, Set<String> codes, User actor) {
        userPermissionRepository.deleteByUser_Id(target.getId());
        userPermissionRepository.flush();
        PermissionCatalog.orderedCodes(codes).forEach(code -> {
            UserPermission permission = new UserPermission();
            permission.setUser(target);
            permission.setPermissionCode(code);
            permission.setGrantedBy(actor);
            userPermissionRepository.save(permission);
        });

        UserPermissionConfiguration configuration =
                userPermissionConfigurationRepository.findById(target.getId()).orElse(null);
        boolean newConfiguration = configuration == null;
        if (newConfiguration) {
            configuration = new UserPermissionConfiguration();
            configuration.setUser(target);
        }
        configuration.setConfiguredBy(actor);
        configuration.setConfiguredAt(OffsetDateTime.now(ZoneOffset.UTC));
        // Assigned shared IDs are not a reliable isNew signal. Persist the first configuration;
        // updating an already managed one avoids Hibernate's transient @MapsId merge path.
        if (newConfiguration) {
            entityManager.persist(configuration);
        } else {
            userPermissionConfigurationRepository.save(configuration);
        }
    }

    /** Khóa/mở khóa tài khoản; không cho khóa quản trị viên cuối cùng, khóa thì thu hồi phiên đăng nhập. */
    @Transactional
    public UserAccessResponse updateUserStatus(String userId, boolean active) {
        userRepository.lockActiveAdmins();
        User actor = currentUserService.requireCurrentUser();
        User target = requireUser(userId);
        if (actor.getId().equals(userId) && !active) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể tự vô hiệu hóa tài khoản đang đăng nhập");
        }
        preventLastAdminChange(target, target.getRole(), active);
        boolean before = target.isActive();
        target.setActive(active);
        // Khóa/mở tài khoản ở trang phân quyền cũng đồng bộ trạng thái hồ sơ nhân viên.
        if (target instanceof Employee employee) {
            employee.setStatus(active ? EmployeeStatus.ACTIVE : EmployeeStatus.INACTIVE);
        }
        userRepository.save(target);
        if (before != active && active) notifyUser(target, "Tài khoản đã được kích hoạt", "Bạn có thể sử dụng lại tài khoản.");
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.ACCESS_CONTROL_CATEGORY,
                "DOI_TRANG_THAI",
                "Thay đổi trạng thái tài khoản",
                "USER",
                userId,
                target.getFullName(),
                Map.of("active", before),
                Map.of("active", active),
                actor,
                Map.of("username", target.getUsername()));
        return UserAccessResponse.from(target, permissionService.getEffectivePermissions(target));
    }

    /** Gửi thông báo hệ thống về thay đổi quyền cho một người. */
    private void notifyUser(User user, String title, String content) {
        notifier.users("RBAC:USER:" + user.getId() + ":" + UUID.randomUUID(), List.of(user.getId()),
                title, content, NotifyKind.SYSTEM, NotificationPriority.IMPORTANT,
                user.getRole() == UserRole.STUDENT ? "/student/preferences" : "/preferences");
    }

    /** Vai trò kèm tên hiển thị và quyền đang cấp. */
    private RoleAccessResponse toRoleResponse(UserRole role) {
        String name = roleDisplayName(role);
        return new RoleAccessResponse(
                role.name(),
                name,
                permissionService.getEffectivePermissions(role),
                PermissionCatalog.orderedCodes(PermissionCatalog.assignableCodes(role)),
                role != UserRole.ADMIN);
    }

    /** Tên hiển thị của vai trò. */
    private String roleDisplayName(UserRole role) {
        return switch (role) {
            case ADMIN -> "Quản trị viên";
            case EMPLOYEE -> "Nhân viên";
            case STUDENT -> "Sinh viên";
        };
    }

    /** Tài khoản chưa xóa theo id; không thấy thì 404. */
    private User requireUser(String userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
    }

    /** Không cho thay đổi làm hệ thống không còn quản trị viên đang hoạt động. */
    private void preventLastAdminChange(User target, UserRole resultingRole, boolean resultingActive) {
        if (target.getRole() == UserRole.ADMIN
                && (!resultingActive || resultingRole != UserRole.ADMIN)
                && target.isActive() && userRepository.lockActiveAdmins().size() <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hệ thống phải còn ít nhất một quản trị viên hoạt động");
        }
    }

    /** Không cho đổi vai trò giữa sinh viên và nhân viên (khác loại hồ sơ). */
    private void preventIncompatibleProfileRoleChange(User target, UserRole newRole) {
        boolean currentRoleIsStudent = target.getRole() == UserRole.STUDENT;
        boolean newRoleIsStudent = newRole == UserRole.STUDENT;
        if (currentRoleIsStudent != newRoleIsStudent) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Không thể chuyển trực tiếp giữa vai trò sinh viên và vai trò nhân sự. "
                            + "Hãy dùng quy trình tạo hồ sơ sinh viên hoặc nhân viên tương ứng.");
        }
    }

    /** Các phần tử của tập nguồn không có trong tập loại trừ (giữ thứ tự). */
    private Set<String> difference(Set<String> source, Set<String> excluded) {
        LinkedHashSet<String> result = new LinkedHashSet<>(source);
        result.removeAll(excluded);
        return result;
    }
}
