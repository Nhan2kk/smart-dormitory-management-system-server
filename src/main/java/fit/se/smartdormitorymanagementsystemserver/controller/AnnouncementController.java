package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementDeliveryStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AnnouncementResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotifyDeliveryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.AnnouncementRecipientDirectory;
import fit.se.smartdormitorymanagementsystemserver.service.AnnouncementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý thông báo chung gửi tới sinh viên/nhân viên. */
@RestController
@RequestMapping("/management/announcements")
public class AnnouncementController {
    private final AnnouncementService announcementService;
    private final AnnouncementRecipientDirectory recipientDirectory;

    /** Tạo controller dùng service thông báo và danh bạ người nhận. */
    public AnnouncementController(
            AnnouncementService announcementService, AnnouncementRecipientDirectory recipientDirectory) {
        this.announcementService = announcementService;
        this.recipientDirectory = recipientDirectory;
    }

    /** Danh sách thông báo phân trang, lọc theo trạng thái. */
    @ReadRateLimit(key = "announcement.getAll")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<PageResponse<AnnouncementResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDirection) {
        return ResponseEntity.ok(announcementService.getAll(page, size, status, sortBy, sortDirection));
    }

    /** Chi tiết một thông báo. */
    @PostMapping("/{id}/detail")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.getById(id));
    }

    /** Thống kê gửi của thông báo: số người nhận, đã đọc, chưa đọc. */
    @PostMapping("/{id}/delivery-stats")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementDeliveryStatsResponse> getDeliveryStats(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.getDeliveryStats(id));
    }

    /** Danh sách người nhận của thông báo kèm trạng thái đọc, phân trang. */
    @ReadRateLimit(key = "announcement.getDeliveries")
    @PostMapping("/{id}/deliveries")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<PageResponse<NotifyDeliveryResponse>> getDeliveries(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(announcementService.getDeliveries(id, page, size));
    }

    /** Người nhận (mã, họ tên, đã đọc / đã xác nhận); thông báo chưa gửi trả người sẽ nhận. */
    @ReadRateLimit(key = "announcement.getRecipients")
    @PostMapping("/{id}/recipients")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<PageResponse<AnnouncementRecipientResponse>> getRecipients(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDirection) {
        return ResponseEntity.ok(recipientDirectory.getRecipients(id, page, size, sortBy, sortDirection));
    }

    /** Tạo thông báo nháp. */
    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<AnnouncementResponse> create(@Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(announcementService.create(request));
    }

    /** Sửa nội dung, đối tượng nhận của thông báo chưa phát hành. */
    @PostMapping("/{id}/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> update(
            @PathVariable String id, @Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.ok(announcementService.update(id, request));
    }

    /** Phát hành thông báo: gửi tới mọi người nhận thuộc đối tượng đã chọn. */
    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.gui')")
    public ResponseEntity<AnnouncementResponse> publish(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.publish(id));
    }

    /** Dừng lặp lại thông báo: không gửi thêm lần nào nữa, các lần đã gửi giữ nguyên. */
    @PostMapping("/{id}/stop-recurrence")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> stopRecurrence(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.stopRecurrence(id));
    }

    /** Hủy thông báo. */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('thong_bao.quan_ly')")
    public ResponseEntity<AnnouncementResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(announcementService.cancel(id));
    }
}
