package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudiencePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.DirectNotifyRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetOption;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetResolveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDispatchResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.NotificationTargetDirectory;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API gửi thông báo trực tiếp tới người dùng hoặc nhóm người dùng. */
@RestController
@RequestMapping("/management/notifications")
public class ManagementNotifyController {
    private final NotifyService notifyService;
    private final NotificationTargetDirectory targetDirectory;

    /** Tạo controller dùng service thông báo và danh bạ đối tượng nhận. */
    public ManagementNotifyController(NotifyService notifyService, NotificationTargetDirectory targetDirectory) {
        this.notifyService = notifyService;
        this.targetDirectory = targetDirectory;
    }

    /** Gửi thông báo trực tiếp tới các người nhận đã chọn. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<NotifyDispatchResponse> createDirect(
            @Valid @RequestBody DirectNotifyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(notifyService.createDirect(request));
    }

    /** Tìm người dùng / tòa / tầng / phòng để chọn làm người nhận. */
    @ReadRateLimit(key = "managementNotify.searchTargets")
    @PostMapping("/targets/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<List<NotificationTargetOption>> searchTargets(
            @Valid @RequestBody NotificationTargetSearchRequest request) {
        return ResponseEntity.ok(targetDirectory.search(request));
    }

    /** Nhãn hiển thị của các đối tượng nhận đã chọn (khi gửi lại / sửa thông báo cũ). */
    @ReadRateLimit(key = "managementNotify.resolveTargets")
    @PostMapping("/targets/resolve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<List<NotificationTargetOption>> resolveTargets(
            @Valid @RequestBody NotificationTargetResolveRequest request) {
        return ResponseEntity.ok(targetDirectory.resolve(request));
    }

    /** Số người sẽ nhận với phạm vi đã chọn, để hiển thị trước khi gửi. */
    @PostMapping("/audience/preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<AudiencePreviewResponse> previewAudience(@Valid @RequestBody AudienceRequest request) {
        return ResponseEntity.ok(targetDirectory.preview(request));
    }
}
