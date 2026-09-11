package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementDeliveryStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDeliveryResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AnnouncementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/announcements")
public class AnnouncementController {
    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<PageResponse<AnnouncementResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(announcementService.getAll(page, size, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.getById(id));
    }

    @GetMapping("/{id}/delivery-stats")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementDeliveryStatsResponse> getDeliveryStats(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.getDeliveryStats(id));
    }

    @GetMapping("/{id}/deliveries")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<PageResponse<NotifyDeliveryResponse>> getDeliveries(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(announcementService.getDeliveries(id, page, size));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<AnnouncementResponse> create(@Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(announcementService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> update(
            @PathVariable String id, @Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.ok(announcementService.update(id, request));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<AnnouncementResponse> publish(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.publish(id));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.cancel(id));
    }
}
