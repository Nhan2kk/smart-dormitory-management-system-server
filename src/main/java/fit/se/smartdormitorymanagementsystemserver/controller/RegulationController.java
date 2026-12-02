package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationBatchUploadResult;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationCategoryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationCategoryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationDocumentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RegulationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API quản lý văn bản nội quy (tài liệu nguồn của trợ lý AI). */
@RestController
@RequestMapping("/management/regulations")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.xem')")
public class RegulationController {
    private final RegulationService service;

    /** Tạo controller dùng service nội quy. */
    public RegulationController(RegulationService service) {
        this.service = service;
    }

    /** Tìm văn bản nội quy theo từ khóa, danh mục, trạng thái; phân trang. */
    @ReadRateLimit(key = "regulation.list")
    @PostMapping("/search")
    public PageResponse<RegulationDocumentResponse> list(@RequestBody(required = false) RegulationSearchRequest request) {
        RegulationSearchRequest filter = request == null ? RegulationSearchRequest.defaults() : request;
        return service.list(filter.page(), filter.size(), filter.keyword(), filter.categoryId(), filter.status(),
                filter.sortBy(), filter.sortDirection());
    }

    /** Chi tiết một văn bản nội quy. */
    @PostMapping("/detail")
    public RegulationDocumentResponse get(@Valid @RequestBody IdRequest request) {
        return service.get(request.id());
    }

    /** Tải lên một văn bản nội quy và gửi sang AI để lập chỉ mục (mặc định công bố ngay). */
    @PostMapping(consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public ResponseEntity<RegulationDocumentResponse> upload(
            @RequestPart MultipartFile file,
            @RequestPart String title,
            @RequestPart String categoryId,
            @RequestPart(required = false) String published) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.upload(file, title, categoryId, published == null || Boolean.parseBoolean(published)));
    }

    /** Tải lên nhiều văn bản cùng lúc; trả kết quả từng tệp, xử lý bất đồng bộ. */
    @PostMapping(value = "/batch", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public Callable<List<RegulationBatchUploadResult>> uploadBatch(
            @RequestPart("files") List<MultipartFile> files,
            @RequestPart String title, @RequestPart String categoryId,
            @RequestPart(required = false) String published) {
        return () -> service.uploadBatch(files, title, categoryId, published == null || Boolean.parseBoolean(published));
    }

    /** Sửa tiêu đề, danh mục hoặc trạng thái công bố của văn bản. */
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public RegulationDocumentResponse update(
            @PathVariable String id, @Valid @RequestBody RegulationUpdateRequest request) {
        return service.update(id, request);
    }

    /** Xóa văn bản nội quy (kèm chỉ mục ở AI). */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Danh mục nội quy. */
    @ReadRateLimit(key = "regulation.categories")
    @PostMapping("/categories/search")
    public List<RegulationCategoryResponse> categories() {
        return service.categories();
    }

    /** Thêm danh mục nội quy. */
    @PostMapping("/categories")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public ResponseEntity<RegulationCategoryResponse> createCategory(
            @Valid @RequestBody RegulationCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCategory(request));
    }

    /** Xóa danh mục nội quy chưa có văn bản. */
    @DeleteMapping("/categories/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('noi_quy.quan_ly')")
    public ResponseEntity<Void> deleteCategory(@PathVariable String id) {
        service.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }
}
