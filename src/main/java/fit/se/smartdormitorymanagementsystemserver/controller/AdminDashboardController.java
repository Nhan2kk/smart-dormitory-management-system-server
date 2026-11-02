package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API số liệu tổng quan cho bảng điều khiển của ban quản lý. */
@RestController
@RequestMapping("/management/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('bang_dieu_khien.xem'))")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    /** Tổng quan dashboard admin theo khoảng thời gian {@code from}–{@code to} (YYYY-MM-DD). */
    @PostMapping("/overview")
    public ResponseEntity<AdminDashboardResponse> getOverview(
            @RequestBody(required = false) AdminDashboardRequest request) {
        return ResponseEntity.ok(adminDashboardService.getOverview(request));
    }
}
