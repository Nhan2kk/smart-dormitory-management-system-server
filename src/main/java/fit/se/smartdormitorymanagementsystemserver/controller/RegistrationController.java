package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/registrations")
public class RegistrationController {
    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
    public ResponseEntity<RegistrationResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(registrationService.getById(id));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
    public ResponseEntity<PageResponse<RegistrationResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(registrationService.search(page, size, status));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xu_ly')")
    public ResponseEntity<RegistrationResponse> approve(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.approve(id, request != null ? request.note() : null));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xu_ly')")
    public ResponseEntity<RegistrationResponse> reject(
            @PathVariable String id, @RequestBody(required = false) RegistrationProcessRequest request) {
        return ResponseEntity.ok(registrationService.reject(id, request != null ? request.note() : null));
    }
}
