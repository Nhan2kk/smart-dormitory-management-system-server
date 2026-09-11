package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.PermissionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RoleAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RolePermission;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RolePermissionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessControlService {
    private final RolePermissionRepository rolePermissionRepository;
    private final AuditLogService auditLogService;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    public AccessControlService(
            RolePermissionRepository rolePermissionRepository,
            AuditLogService auditLogService,
            UserRepository userRepository,
            CurrentUserService currentUserService,
            PermissionService permissionService) {
        this.rolePermissionRepository = rolePermissionRepository;
        this.auditLogService = auditLogService;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> getPermissions() {
        return PermissionCatalog.ALL.stream().map(PermissionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<RoleAccessResponse> getRoles() {
        return Arrays.stream(UserRole.values()).map(this::toRoleResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<UserAccessResponse> getUsers() {
        return userRepository.findAll().stream()
                .map(user -> UserAccessResponse.from(
                        user, permissionService.getEffectivePermissions(user.getRole())))
                .toList();
    }

    @Transactional
    public RoleAccessResponse updateRolePermissions(UserRole role, Set<String> requestedCodes) {
        if (role != UserRole.EMPLOYEE) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Chỉ quyền của vai trò nhân viên được phép cấu hình");
        }
        if (!PermissionCatalog.ALL_CODES.containsAll(requestedCodes)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách chứa mã quyền không hợp lệ");
        }
        if (requestedCodes.contains("*")
                || requestedCodes.contains(fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes.ACCESS_CONTROL_MANAGE)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể cấp quyền quản trị hệ thống cho nhân viên");
        }

        Set<String> before = permissionService.getEffectivePermissions(role);
        User actor = currentUserService.requireCurrentUser();
        rolePermissionRepository.deleteByRole(role);
        rolePermissionRepository.flush();
        PermissionCatalog.orderedCodes(requestedCodes).forEach(code -> {
            RolePermission permission = new RolePermission();
            permission.setRole(role);
            permission.setPermissionCode(code);
            permission.setGrantedBy(actor.getId());
            rolePermissionRepository.save(permission);
        });
        Set<String> grantedPermissions = difference(requestedCodes, before);
        Set<String> revokedPermissions = difference(before, requestedCodes);
        auditLogService.recordSuccess(
                AuditLogService.ACCESS_CONTROL_CATEGORY,
                "CAP_NHAT_QUYEN_VAI_TRO",
                "Cập nhật quyền của vai trò Nhân viên",
                "ROLE",
                role.name(),
                "Nhân viên",
                before,
                requestedCodes,
                actor,
                Map.of(
                        "grantedPermissions", grantedPermissions,
                        "revokedPermissions", revokedPermissions));
        return toRoleResponse(role);
    }

    @Transactional
    public UserAccessResponse updateUserRole(String userId, UserRole newRole) {
        User actor = currentUserService.requireCurrentUser();
        User target = requireUser(userId);
        preventIncompatibleProfileRoleChange(target, newRole);
        preventLastAdminChange(target, newRole, target.isActive());
        UserRole before = target.getRole();
        target.setRole(newRole);
        userRepository.save(target);
        auditLogService.recordSuccess(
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
        return UserAccessResponse.from(target, permissionService.getEffectivePermissions(newRole));
    }

    @Transactional
    public UserAccessResponse updateUserStatus(String userId, boolean active) {
        User actor = currentUserService.requireCurrentUser();
        User target = requireUser(userId);
        if (actor.getId().equals(userId) && !active) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể tự vô hiệu hóa tài khoản đang đăng nhập");
        }
        preventLastAdminChange(target, target.getRole(), active);
        boolean before = target.isActive();
        target.setActive(active);
        userRepository.save(target);
        auditLogService.recordSuccess(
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
        return UserAccessResponse.from(target, permissionService.getEffectivePermissions(target.getRole()));
    }

    private RoleAccessResponse toRoleResponse(UserRole role) {
        String name = switch (role) {
            case ADMIN -> "Quản trị viên";
            case EMPLOYEE -> "Nhân viên";
            case STUDENT -> "Sinh viên";
        };
        return new RoleAccessResponse(role.name(), name, permissionService.getEffectivePermissions(role), role == UserRole.EMPLOYEE);
    }

    private User requireUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
    }

    private void preventLastAdminChange(User target, UserRole resultingRole, boolean resultingActive) {
        if (target.getRole() == UserRole.ADMIN
                && (!resultingActive || resultingRole != UserRole.ADMIN)
                && userRepository.countByRoleAndActiveTrue(UserRole.ADMIN) <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hệ thống phải còn ít nhất một quản trị viên hoạt động");
        }
    }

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

    private Set<String> difference(Set<String> source, Set<String> excluded) {
        LinkedHashSet<String> result = new LinkedHashSet<>(source);
        result.removeAll(excluded);
        return result;
    }
}
