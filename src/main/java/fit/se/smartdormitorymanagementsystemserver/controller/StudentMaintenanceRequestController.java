package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/maintenance-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('bao_tri.xem')")
public class StudentMaintenanceRequestController {
    private final SupportMaintenanceRequestService service;

    public StudentMaintenanceRequestController(SupportMaintenanceRequestService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PageResponse<SupportMaintenanceRequestResponse>> getRequests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SupportMaintenanceRequestResponse> getRequest(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping
    public ResponseEntity<SupportMaintenanceRequestResponse> create(
            @Valid @RequestBody SupportMaintenanceRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @PutMapping("/{id}/confirmation")
    public ResponseEntity<SupportMaintenanceRequestResponse> confirm(
            @PathVariable String id,
            @RequestBody(required = false) SupportMaintenanceConfirmRequest request) {
        return ResponseEntity.ok(service.confirmByStudent(id, request));
    }
}
