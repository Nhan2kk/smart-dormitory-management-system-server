package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API xem nhật ký thao tác hệ thống. */
@RestController
@RequestMapping("/management/audit-logs")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('nhat_ky_he_thong.xem')")
public class AuditLogController {
    private final AuditLogService service;

    /** Tạo controller dùng service nhật ký hệ thống. */
    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    /** Các thao tác gần nhất trong hệ thống. */
    @ReadRateLimit(key = "auditLog.getLatest")
    @PostMapping("/search")
    public List<AuditLog> getLatest() {
        return service.getLatest();
    }
}
