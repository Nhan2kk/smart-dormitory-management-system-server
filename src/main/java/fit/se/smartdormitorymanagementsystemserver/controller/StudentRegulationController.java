package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationDocumentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.StudentRegulationCategoriesResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.StudentRegulationSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.StudentRegulationResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RegulationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sinh viên xem các văn bản nội quy đã công bố (bản đang xử lý, ẩn hoặc lỗi không trả về). */
@RestController
@RequestMapping("/student/regulations")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('noi_quy.xem')")
public class StudentRegulationController {
    private final RegulationService service;

    /** Tạo controller dùng service nội quy. */
    public StudentRegulationController(RegulationService service) {
        this.service = service;
    }

    /** Văn bản nội quy đã công bố cho sinh viên, phân trang. */
    @ReadRateLimit(key = "studentRegulation.list")
    @PostMapping("/search")
    public PageResponse<StudentRegulationResponse> list(
            @RequestBody(required = false) StudentRegulationSearchRequest request) {
        StudentRegulationSearchRequest filter = request == null ? StudentRegulationSearchRequest.defaults() : request;
        PageResponse<RegulationDocumentResponse> page = service.list(
                filter.page(), filter.size(), filter.keyword(), filter.categoryId(), RegulationStatus.PUBLISHED,
                filter.toSort());
        return new PageResponse<>(
                page.content().stream().map(StudentRegulationResponse::from).toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages(),
                page.first(),
                page.last());
    }

    /** Danh mục nội quy để sinh viên lọc văn bản, kèm số văn bản đã công bố. */
    @ReadRateLimit(key = "studentRegulation.categories")
    @PostMapping("/categories/search")
    public StudentRegulationCategoriesResponse categories() {
        return new StudentRegulationCategoriesResponse(service.publishedCount(), service.publishedCategories());
    }
}
