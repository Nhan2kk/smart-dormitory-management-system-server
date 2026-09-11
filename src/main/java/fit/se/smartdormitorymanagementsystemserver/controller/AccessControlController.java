package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.PermissionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RoleAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.RolePermissionUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserAccessResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserRoleUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.accesscontrol.UserStatusUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.service.AccessControlService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    @GetMapping("/permissions")
    public List<PermissionResponse> getPermissions() {
        return service.getPermissions();
    }

    @GetMapping("/roles")
    public List<RoleAccessResponse> getRoles() {
        return service.getRoles();
    }

    @PutMapping("/roles/{role}/permissions")
    public RoleAccessResponse updateRolePermissions(
            @PathVariable UserRole role,
            @Valid @RequestBody RolePermissionUpdateRequest request) {
        return service.updateRolePermissions(role, request.permissionCodes());
    }

    @GetMapping("/users")
    public List<UserAccessResponse> getUsers() {
        return service.getUsers();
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
}
