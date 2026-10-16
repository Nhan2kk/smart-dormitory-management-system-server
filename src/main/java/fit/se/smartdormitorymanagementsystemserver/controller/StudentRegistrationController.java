package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilitySnapshot;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.RegistrationPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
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

    @GetMapping
    public ResponseEntity<RegistrationResponse> getRegistration() {
        return ResponseEntity.ok(service.getMine());
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegistrationResponse> getRegistration(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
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
    @PostMapping("/availability")
    public ResponseEntity<BedAvailabilitySnapshot> availability() {
        return ResponseEntity.ok(service.availability());
    }

    /** Giữ tạm giường vừa chọn (gọi lại định kỳ để gia hạn). */
    @PostMapping("/bed-holds")
    public ResponseEntity<BedHoldResponse> holdBed(@Valid @RequestBody BedHoldRequest request) {
        return ResponseEntity.ok(service.holdBed(request.bedId(), Boolean.TRUE.equals(request.renew())));
    }

    @PostMapping("/bed-holds/release")
    public ResponseEntity<Void> releaseBedHold() {
        service.releaseBedHold();
        return ResponseEntity.noContent().build();
    }
}
