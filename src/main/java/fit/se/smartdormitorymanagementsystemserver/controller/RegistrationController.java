package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API xét duyệt đơn đăng ký ở KTX. */
@RestController
@RequestMapping("/management/registrations")
public class RegistrationController {
    private final RegistrationService registrationService;

    /** Tạo controller dùng service đơn đăng ký. */
    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    /** Chi tiết một đơn đăng ký. */
    @PostMapping("/detail")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
    public ResponseEntity<RegistrationResponse> getById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(registrationService.getById(request.id()));
    }

    /** Danh sách đơn đăng ký theo trạng thái, phân trang. */
    @ReadRateLimit(key = "registration.search")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
    public ResponseEntity<PageResponse<RegistrationResponse>> search(
            @RequestBody(required = false) RegistrationSearchRequest request) {
        RegistrationSearchRequest filter = request == null ? RegistrationSearchRequest.defaults() : request;
        return ResponseEntity.ok(registrationService.search(filter.page(), filter.size(), filter.status()));
    }

    /** Duyệt đơn đăng ký kèm ghi chú. */
    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xu_ly')")
    public ResponseEntity<RegistrationResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.approve(id, request != null ? request.note() : null));
    }

    /** Từ chối đơn đăng ký kèm lý do. */
    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xu_ly')")
    public ResponseEntity<RegistrationResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.reject(id, request != null ? request.note() : null));
    }
}
