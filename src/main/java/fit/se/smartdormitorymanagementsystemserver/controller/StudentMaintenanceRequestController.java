package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageQueryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API yêu cầu sửa chữa/bảo trì của sinh viên. */
@RestController
@RequestMapping("/student/maintenance-requests")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('bao_tri.xem')")
public class StudentMaintenanceRequestController {
    private final SupportMaintenanceRequestService service;

    /** Tạo controller dùng service bảo trì. */
    public StudentMaintenanceRequestController(SupportMaintenanceRequestService service) {
        this.service = service;
    }

    /** Yêu cầu bảo trì của sinh viên, phân trang. */
    @ReadRateLimit(key = "studentMaintenanceRequest.getRequests")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<SupportMaintenanceRequestResponse>> getRequests(@RequestBody(required = false) PageQueryRequest request) {
        PageQueryRequest paging = request == null ? PageQueryRequest.defaults() : request;
        return ResponseEntity.ok(service.getMine(paging.page(), paging.size()));
    }

    /** Chi tiết một yêu cầu bảo trì của sinh viên. */
    @PostMapping("/detail")
    public ResponseEntity<SupportMaintenanceRequestResponse> getRequest(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Gửi yêu cầu sửa chữa (mô tả, vị trí, ảnh). */
    @PostMapping
    public ResponseEntity<SupportMaintenanceRequestResponse> create(
            @Valid @RequestBody SupportMaintenanceRequestCreateRequest request) {
        return ResponseEntity.ok(service.create(request));
    }

    /** Sinh viên xác nhận đã sửa xong hoặc chưa đạt, kèm đánh giá. */
    @PutMapping("/{id}/confirmation")
    public ResponseEntity<SupportMaintenanceRequestResponse> confirm(
            @PathVariable String id,
            @RequestBody(required = false) SupportMaintenanceConfirmRequest request) {
        return ResponseEntity.ok(service.confirmByStudent(id, request));
    }
}
