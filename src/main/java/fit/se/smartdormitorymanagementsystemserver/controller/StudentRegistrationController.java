package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilityRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilitySnapshot;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import org.springframework.http.HttpStatus;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.RegistrationPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/registrations")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('dang_ky.xem')")
public class StudentRegistrationController {
    private final RegistrationService service;
    private final RegistrationPaymentService paymentService;

    public StudentRegistrationController(RegistrationService service, RegistrationPaymentService paymentService) {
        this.service = service;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<RegistrationResponse> create(
            @Valid @RequestBody RegistrationRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @PostMapping("/mine")
    public ResponseEntity<RegistrationResponse> getRegistration() {
        return ResponseEntity.ok(service.getMine());
    }

    @PostMapping("/detail")
    public ResponseEntity<RegistrationResponse> getRegistration(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    @PostMapping("/{id}/payment-init")
    public ResponseEntity<?> initPayment(@PathVariable String id) {
        return ResponseEntity.ok(paymentService.initPayment(id));
    }

    @PostMapping("/{id}/payment-status")
    public ResponseEntity<?> paymentStatus(@PathVariable String id) {
        return ResponseEntity.ok(paymentService.getStatus(id));
    }

    @PostMapping("/{id}/cancellation")
    public ResponseEntity<RegistrationResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(service.cancel(id));
    }

    /** Số giường còn chọn được theo phòng/tầng/tòa + giường người khác đang giữ (cập nhật tiếp qua WebSocket). */
    @ReadRateLimit(key = "studentRegistration.availability")
    @PostMapping("/availability")
    public ResponseEntity<BedAvailabilitySnapshot> availability(
            @RequestBody(required = false) BedAvailabilityRequest request) {
        return ResponseEntity.ok(service.availability(request != null ? request.campaignId() : null));
    }

    /** Xem trước kỳ lưu trú, số tháng phải đóng, cách tính và số tiền trước khi gửi đăng ký. */
    @PostMapping("/price-preview")
    public ResponseEntity<RegistrationPricePreviewResponse> pricePreview(
            @RequestBody RegistrationPricePreviewResponse.Request request) {
        if (request == null || request.campaignId() == null || request.roomId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu đợt đăng ký hoặc phòng");
        }
        return ResponseEntity.ok(service.previewPrice(request.campaignId(), request.roomId()));
    }

    /** Giữ tạm giường vừa chọn (gọi lại định kỳ để gia hạn). */
    @PostMapping("/bed-holds")
    public ResponseEntity<BedHoldResponse> holdBed(@Valid @RequestBody BedHoldRequest request) {
        return ResponseEntity.ok(
                service.holdBed(request.bedId(), Boolean.TRUE.equals(request.renew()), request.campaignId()));
    }

    @PostMapping("/bed-holds/release")
    public ResponseEntity<Void> releaseBedHold() {
        service.releaseBedHold();
        return ResponseEntity.noContent().build();
    }
}
