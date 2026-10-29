package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.NextCampaignSuggestionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignDetailsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/registration-campaigns")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('dot_dang_ky.quan_ly'))")
public class RegistrationCampaignController {
    private final RegistrationCampaignService service;

    public RegistrationCampaignController(RegistrationCampaignService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "registrationCampaign.search")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<RegistrationCampaignResponse>> search(
            @RequestBody(required = false) RegistrationCampaignSearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    @PostMapping("/details")
    public ResponseEntity<RegistrationCampaignResponse> details(
            @RequestBody RegistrationCampaignDetailsRequest request) {
        if (request == null || request.id() == null || request.id().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã đợt đăng ký");
        }
        return ResponseEntity.ok(service.details(request.id()));
    }

    @PostMapping
    public ResponseEntity<RegistrationCampaignResponse> create(
            @RequestBody RegistrationCampaignSaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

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

    /** Tham số gợi ý để điền sẵn form "Tạo đợt kỳ sau" (không lưu). */
    @PostMapping("/{id}/next-suggestion")
    public ResponseEntity<NextCampaignSuggestionResponse> nextSuggestion(@PathVariable String id) {
        return ResponseEntity.ok(service.nextSuggestion(id));
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<RegistrationCampaignResponse> closeEarly(@PathVariable String id) {
        return ResponseEntity.ok(service.closeEarly(id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<RegistrationCampaignResponse> cancel(@PathVariable String id) {
        return ResponseEntity.ok(service.cancel(id));
    }
}
