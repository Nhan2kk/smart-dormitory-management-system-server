package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.DirectNotifyRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDispatchResponse;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/notifications")
public class ManagementNotifyController {
    private final NotifyService notifyService;

    public ManagementNotifyController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<NotifyDispatchResponse> createDirect(
            @Valid @RequestBody DirectNotifyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(notifyService.createDirect(request));
    }
}
