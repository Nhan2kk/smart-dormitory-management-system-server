package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/audit-logs")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('nhat_ky_he_thong.xem')")
public class AuditLogController {
    private final AuditLogService service;

    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "auditLog.getLatest")
    @PostMapping("/search")
    public List<AuditLog> getLatest() {
        return service.getLatest();
    }
}
