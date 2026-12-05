package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermIdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.StayTermService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý kỳ lưu trú (dùng chung quyền với đợt đăng ký). */
@RestController
@RequestMapping("/management/stay-terms")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('dot_dang_ky.xem', 'dot_dang_ky.quan_ly'))")
public class StayTermController {
    private final StayTermService service;

    /** Tạo controller dùng service kỳ lưu trú. */
    public StayTermController(StayTermService service) {
        this.service = service;
    }

    /** Tìm kỳ lưu trú theo từ khóa, năm học, trạng thái; phân trang. */
    @ReadRateLimit(key = "stayTerm.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<StayTermResponse>> search(
            @RequestBody(required = false) StayTermSearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    /** Chi tiết một kỳ lưu trú. */
    @PostMapping("/detail")
    public ResponseEntity<StayTermResponse> detail(@RequestBody StayTermIdRequest request) {
        return ResponseEntity.ok(service.details(request == null ? null : request.id()));
    }

    /** Tạo kỳ lưu trú. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping
    public ResponseEntity<StayTermResponse> create(@RequestBody StayTermSaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    /** Sửa kỳ lưu trú. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/{id}/update")
    public ResponseEntity<StayTermResponse> update(@PathVariable String id, @RequestBody StayTermSaveRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    /** Xóa kỳ lưu trú chưa có đợt đăng ký. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/delete")
    public ResponseEntity<Void> delete(@RequestBody StayTermIdRequest request) {
        service.delete(request == null ? null : request.id());
        return ResponseEntity.noContent().build();
    }
}
