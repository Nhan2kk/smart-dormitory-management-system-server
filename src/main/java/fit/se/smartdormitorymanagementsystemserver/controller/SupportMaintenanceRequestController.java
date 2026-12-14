package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRepairRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestSearchRequest;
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

/** API xử lý yêu cầu sửa chữa/bảo trì cho ban quản lý. */
@RestController
@RequestMapping("/management/maintenance-requests")
public class SupportMaintenanceRequestController {
    private final SupportMaintenanceRequestService service;

    /** Tạo controller dùng service bảo trì. */
    public SupportMaintenanceRequestController(SupportMaintenanceRequestService service) {
        this.service = service;
    }

    /** Chi tiết một yêu cầu bảo trì. */
    @PostMapping("/detail")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('bao_tri.xem')")
    public ResponseEntity<SupportMaintenanceRequestResponse> getById(@Valid @RequestBody IdRequest request) {
        return ResponseEntity.ok(service.getById(request.id()));
    }

    /** Tìm yêu cầu bảo trì theo trạng thái, mức ưu tiên, loại, phòng; phân trang. */
    @ReadRateLimit(key = "supportMaintenanceRequest.search")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('bao_tri.xem')")
    public ResponseEntity<PageResponse<SupportMaintenanceRequestResponse>> search(
            @RequestBody(required = false) SupportMaintenanceRequestSearchRequest request) {
        SupportMaintenanceRequestSearchRequest filter =
                request == null ? SupportMaintenanceRequestSearchRequest.defaults() : request;
        return ResponseEntity.ok(service.search(filter.page(), filter.size(), filter.keyword(), filter.status(),
                filter.priority(), filter.issueType(), filter.buildingId(), filter.stayTermId(), filter.sortBy(), filter.sortDirection()));
    }

    /** Tiếp nhận yêu cầu và phân công xử lý. */
    @PutMapping("/{id}/receive")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('bao_tri.xu_ly')")
    public ResponseEntity<SupportMaintenanceRequestResponse> receive(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceProcessRequest request) {
        return ResponseEntity.ok(service.receive(id, request));
    }

    /** Từ chối yêu cầu kèm lý do. */
    @PutMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('bao_tri.xu_ly')")
    public ResponseEntity<SupportMaintenanceRequestResponse> reject(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceProcessRequest request) {
        return ResponseEntity.ok(service.reject(id, request));
    }

    /** Ghi nhận đã sửa xong, chi phí và bên chịu chi phí. */
    @PutMapping("/{id}/repair")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('bao_tri.xu_ly')")
    public ResponseEntity<SupportMaintenanceRequestResponse> repair(
            @PathVariable String id, @RequestBody(required = false) SupportMaintenanceRepairRequest request) {
        return ResponseEntity.ok(service.markRepaired(id, request));
    }

}
