package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.PermissionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RoleAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RolePermissionUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserPermissionUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserRoleUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserStatusUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.AccessControlService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/access-control")
@PreAuthorize("hasRole('ADMIN')")
public class AccessControlController {
    private final AccessControlService service;

    public AccessControlController(AccessControlService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "accessControl.getPermissions")
    @PostMapping("/permissions/search")
    public List<PermissionResponse> getPermissions() {
        return service.getPermissions();
    }

    @ReadRateLimit(key = "accessControl.getRoles")
    @PostMapping("/roles/search")
    public List<RoleAccessResponse> getRoles() {
        return service.getRoles();
    }

    @PutMapping("/roles/{role}/permissions")
    public RoleAccessResponse updateRolePermissions(
            @PathVariable UserRole role,
            @Valid @RequestBody RolePermissionUpdateRequest request) {
        return service.updateRolePermissions(role, request.permissionCodes());
    }

    @ReadRateLimit(key = "accessControl.getStudentUsers")
    @PostMapping("/users/students/search")
    public List<UserAccessResponse> getStudentUsers() {
        return service.getStudentUsers();
    }

    @ReadRateLimit(key = "accessControl.getEmployeeUsers")
    @PostMapping("/users/employees/search")
    public List<UserAccessResponse> getEmployeeUsers() {
        return service.getEmployeeUsers();
    }

    @PatchMapping("/users/{id}/role")
    public UserAccessResponse updateUserRole(
            @PathVariable String id,
            @Valid @RequestBody UserRoleUpdateRequest request) {
        return service.updateUserRole(id, request.role());
    }

    @PatchMapping("/users/{id}/status")
    public UserAccessResponse updateUserStatus(
            @PathVariable String id,
            @RequestBody UserStatusUpdateRequest request) {
        return service.updateUserStatus(id, request.active());
    }

    @PutMapping("/users/{id}/permissions")
    public UserAccessResponse updateEmployeePermissions(
            @PathVariable String id,
            @Valid @RequestBody UserPermissionUpdateRequest request) {
        return service.updateEmployeePermissions(id, request.permissionCodes());
    }
}
