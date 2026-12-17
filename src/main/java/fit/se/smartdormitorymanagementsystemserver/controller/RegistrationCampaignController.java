package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.CampaignFreeBedsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.CampaignFreeBedsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.NextCampaignSuggestionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignDetailsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý đợt đăng ký ở KTX. */
@RestController
@RequestMapping("/management/registration-campaigns")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAnyAuthority('dot_dang_ky.xem', 'dot_dang_ky.quan_ly'))")
public class RegistrationCampaignController {
    private final RegistrationCampaignService service;

    /** Tạo controller dùng service đợt đăng ký. */
    public RegistrationCampaignController(RegistrationCampaignService service) {
        this.service = service;
    }

    /** Tìm đợt đăng ký theo trạng thái, kỳ lưu trú, thời gian, từ khóa; phân trang. */
    @ReadRateLimit(key = "registrationCampaign.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<RegistrationCampaignResponse>> search(
            @RequestBody(required = false) RegistrationCampaignSearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    /** Chi tiết một đợt đăng ký; thiếu mã đợt trả 400. */
    @PostMapping("/details")
    public ResponseEntity<RegistrationCampaignResponse> details(
            @RequestBody RegistrationCampaignDetailsRequest request) {
        if (request == null || request.id() == null || request.id().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã đợt đăng ký");
        }
        return ResponseEntity.ok(service.details(request.id()));
    }

    /** Tạo đợt đăng ký (thời gian, đối tượng, chỉ tiêu theo tòa). */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping
    public ResponseEntity<RegistrationCampaignResponse> create(
            @RequestBody RegistrationCampaignSaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    /** Cập nhật đợt đăng ký chưa kết thúc. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/{id}/update")
    public ResponseEntity<RegistrationCampaignResponse> update(
            @PathVariable String id, @RequestBody RegistrationCampaignSaveRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    /** Lượt đăng ký đã dùng/còn lại theo đợt, theo khóa và theo tòa (kèm giường trống theo tầng). */
    @PostMapping("/{id}/stats")
    public ResponseEntity<RegistrationCampaignStatsResponse> stats(@PathVariable String id) {
        return ResponseEntity.ok(service.stats(id));
    }

    /** Số giường còn trống theo tòa cho đợt đang tạo/sửa, để giới hạn chỉ tiêu. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/free-beds")
    public ResponseEntity<CampaignFreeBedsResponse> freeBeds(
            @RequestBody(required = false) CampaignFreeBedsRequest request) {
        return ResponseEntity.ok(service.freeBeds(request == null ? null : request.stayStartDate()));
    }

    /** Tham số gợi ý để điền sẵn form "Tạo đợt kỳ sau" (không lưu). */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/{id}/next-suggestion")
    public ResponseEntity<NextCampaignSuggestionResponse> nextSuggestion(@PathVariable String id) {
        return ResponseEntity.ok(service.nextSuggestion(id));
    }

    /** Đóng đợt đăng ký sớm. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/{id}/close")
    public ResponseEntity<RegistrationCampaignResponse> closeEarly(@PathVariable String id) {
        return ResponseEntity.ok(service.closeEarly(id));
    }

    /** Xóa đợt đăng ký chưa từng có đơn (xóa mềm); đã có đơn trả 409. */
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('dot_dang_ky.quan_ly')")
    @PostMapping("/delete")
    public ResponseEntity<Void> delete(@RequestBody RegistrationCampaignDetailsRequest request) {
        if (request == null || request.id() == null || request.id().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã đợt đăng ký");
        }
        service.delete(request.id());
        return ResponseEntity.noContent().build();
    }
}
