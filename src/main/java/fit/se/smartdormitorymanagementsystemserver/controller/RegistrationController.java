package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/registrations")
public class RegistrationController {
    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping
    public ResponseEntity<RegistrationResponse> create(@Valid @RequestBody RegistrationRequest request) {
        return ResponseEntity.ok(registrationService.create(request));
    }

    @GetMapping("/me")
    public ResponseEntity<RegistrationResponse> getMine() {
        return ResponseEntity.ok(registrationService.getMine());
    }

    @PostMapping("/{id}/pay")
    public ResponseEntity<RegistrationResponse> pay(@PathVariable String id) {
        return ResponseEntity.ok(registrationService.pay(id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<RegistrationResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(registrationService.cancel(id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegistrationResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(registrationService.getById(id));
    }

    @GetMapping
    public ResponseEntity<PageResponse<RegistrationResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(registrationService.search(page, size, status));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<RegistrationResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.approve(id, request != null ? request.note() : null));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<RegistrationResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.reject(id, request != null ? request.note() : null));
    }
}
