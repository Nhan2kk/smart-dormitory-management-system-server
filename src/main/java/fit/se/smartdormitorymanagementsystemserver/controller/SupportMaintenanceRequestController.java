package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRepairRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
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
@RequestMapping("/support-maintenance-requests")
public class SupportMaintenanceRequestController {
    private final SupportMaintenanceRequestService service;

    public SupportMaintenanceRequestController(SupportMaintenanceRequestService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<SupportMaintenanceRequestResponse> create(
            @Valid @RequestBody SupportMaintenanceRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    @GetMapping("/me")
    public ResponseEntity<PageResponse<SupportMaintenanceRequestResponse>> getMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(service.getMine(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SupportMaintenanceRequestResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @GetMapping
    public ResponseEntity<PageResponse<SupportMaintenanceRequestResponse>> search(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String issueType,
            @RequestParam(required = false) String buildingId) {
        return ResponseEntity.ok(service.search(page, size, keyword, status, priority, issueType, buildingId));
    }

    @PutMapping("/{id}/receive")
    public ResponseEntity<SupportMaintenanceRequestResponse> receive(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceProcessRequest request) {
        return ResponseEntity.ok(service.receive(id, request));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<SupportMaintenanceRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }

    @PutMapping("/{id}/repair")
    public ResponseEntity<SupportMaintenanceRequestResponse> repair(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceRepairRequest request) {
        return ResponseEntity.ok(service.markRepaired(id, request));
    }

    @PutMapping("/{id}/confirm")
    public ResponseEntity<SupportMaintenanceRequestResponse> confirm(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceConfirmRequest request) {
        return ResponseEntity.ok(service.confirmByStudent(id, request));
    }
}
