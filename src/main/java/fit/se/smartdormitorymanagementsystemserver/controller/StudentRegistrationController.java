package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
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

    public StudentRegistrationController(RegistrationService service) {
        this.service = service;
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

    @PostMapping("/{id}/payment")
    public ResponseEntity<RegistrationResponse> pay(@PathVariable String id) {
        return ResponseEntity.ok(service.pay(id));
    }

    @PostMapping("/{id}/cancellation")
    public ResponseEntity<RegistrationResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(service.cancel(id));
    }
}
