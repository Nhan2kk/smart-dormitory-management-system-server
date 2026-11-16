package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.WebPushPublicKeyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.WebPushSubscribeRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.WebPushUnsubscribeRequest;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.webpush.WebPushService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API đăng ký nhận thông báo đẩy trên thiết bị cho ứng dụng web (cài ra màn hình chính). */
@RestController
@RequestMapping("/notifications/push")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.xem')")
public class WebPushController {
    private final WebPushService webPushService;
    private final CurrentUserService currentUserService;

    /** Tạo controller dùng service thông báo đẩy. */
    public WebPushController(WebPushService webPushService, CurrentUserService currentUserService) {
        this.webPushService = webPushService;
        this.currentUserService = currentUserService;
    }

    /** Khóa công khai VAPID và trạng thái bật của máy chủ. */
    @PostMapping("/public-key")
    public ResponseEntity<WebPushPublicKeyResponse> publicKey() {
        return ResponseEntity.ok(webPushService.publicKey());
    }

    /** Lưu đăng ký của trình duyệt này cho người dùng hiện tại. */
    @PostMapping("/subscribe")
    public ResponseEntity<Void> subscribe(
            @Valid @RequestBody WebPushSubscribeRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        webPushService.subscribe(currentUserService.requireCurrentUser(), request, userAgent);
        return ResponseEntity.noContent().build();
    }

    /** Bỏ đăng ký của trình duyệt này. */
    @PostMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody WebPushUnsubscribeRequest request) {
        webPushService.unsubscribe(currentUserService.requireCurrentUser(), request.endpoint());
        return ResponseEntity.noContent().build();
    }
}
