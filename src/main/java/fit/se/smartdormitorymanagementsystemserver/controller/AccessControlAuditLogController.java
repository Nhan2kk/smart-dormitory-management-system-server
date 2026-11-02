package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.auditlog.AuditLogResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API nhật ký thay đổi phân quyền (chỉ ADMIN). */
@RestController
@RequestMapping("/management/access-control/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AccessControlAuditLogController {
    private final AuditLogService service;

    /** Tạo controller dùng service nhật ký hệ thống. */
    public AccessControlAuditLogController(AuditLogService service) {
        this.service = service;
    }

    /** Các thay đổi phân quyền gần nhất (vai trò, quyền, trạng thái tài khoản). */
    @ReadRateLimit(key = "accessControlAuditLog.search")
    @PostMapping("/search")
    public List<AuditLogResponse> search() {
        return service.getLatestAccessControl().stream().map(AuditLogResponse::from).toList();
    }
}
