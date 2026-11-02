package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.UnreadCountResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API hộp thư thông báo của người dùng đang đăng nhập. */
@RestController
@RequestMapping("/notifications")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.xem')")
public class NotifyController {
    private final NotifyService notifyService;

    /** Tạo controller dùng service thông báo. */
    public NotifyController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    /** Thông báo của tôi, mới nhất trước, phân trang. */
    @ReadRateLimit(key = "notify.getMine")
    @PostMapping
    public ResponseEntity<PageResponse<NotifyResponse>> getMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notifyService.getMyNotifies(page, size));
    }

    /** Số thông báo chưa đọc. */
    @PostMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount() {
        return ResponseEntity.ok(new UnreadCountResponse(notifyService.getMyUnreadCount()));
    }

    /** Đánh dấu một thông báo đã đọc. */
    @PostMapping("/{id}/read")
    public ResponseEntity<NotifyResponse> markAsRead(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.markAsRead(id));
    }

    /** Đánh dấu tất cả thông báo đã đọc; trả số thông báo đã cập nhật. */
    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Long>> markAllAsRead() {
        return ResponseEntity.ok(Map.of("updatedCount", notifyService.markAllAsRead()));
    }

    /** Xác nhận đã nắm nội dung thông báo yêu cầu xác nhận. */
    @PostMapping("/{id}/acknowledgement")
    public ResponseEntity<NotifyResponse> acknowledge(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.acknowledge(id));
    }
}
