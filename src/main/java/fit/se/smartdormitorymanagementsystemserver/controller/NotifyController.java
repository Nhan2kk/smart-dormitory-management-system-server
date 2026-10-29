package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.UnreadCountResponse;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.xem')")
public class NotifyController {
    private final NotifyService notifyService;

    public NotifyController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @ReadRateLimit(key = "notify.getMine")
    @PostMapping
    public ResponseEntity<PageResponse<NotifyResponse>> getMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notifyService.getMyNotifies(page, size));
    }

    @PostMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount() {
        return ResponseEntity.ok(new UnreadCountResponse(notifyService.getMyUnreadCount()));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<NotifyResponse> markAsRead(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.markAsRead(id));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Long>> markAllAsRead() {
        return ResponseEntity.ok(Map.of("updatedCount", notifyService.markAllAsRead()));
    }

    @PostMapping("/{id}/acknowledgement")
    public ResponseEntity<NotifyResponse> acknowledge(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.acknowledge(id));
    }
}
