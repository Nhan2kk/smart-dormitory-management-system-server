package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.DirectNotifyRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDispatchResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.UnreadCountResponse;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifies")
public class NotifyController {
    private final NotifyService notifyService;

    public NotifyController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @PostMapping
    public ResponseEntity<NotifyDispatchResponse> createDirect(
            @Valid @RequestBody DirectNotifyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(notifyService.createDirect(request));
    }

    @GetMapping("/me")
    public ResponseEntity<PageResponse<NotifyResponse>> getMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notifyService.getMyNotifies(page, size));
    }

    @GetMapping("/me/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount() {
        return ResponseEntity.ok(new UnreadCountResponse(notifyService.getMyUnreadCount()));
    }

    @PatchMapping("/me/{id}/read")
    public ResponseEntity<NotifyResponse> markAsRead(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.markAsRead(id));
    }

    @PatchMapping("/me/read-all")
    public ResponseEntity<Map<String, Long>> markAllAsRead() {
        return ResponseEntity.ok(Map.of("updatedCount", notifyService.markAllAsRead()));
    }

    @PatchMapping("/me/{id}/acknowledge")
    public ResponseEntity<NotifyResponse> acknowledge(@PathVariable String id) {
        return ResponseEntity.ok(notifyService.acknowledge(id));
    }
}
