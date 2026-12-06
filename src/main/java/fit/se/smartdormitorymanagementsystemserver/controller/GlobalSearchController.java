package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.search.GlobalSearchService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API ô tìm kiếm nhanh trên thanh đầu trang quản trị. */
@RestController
@RequestMapping("/management/search")
public class GlobalSearchController {
    private final GlobalSearchService searchService;

    /** Tạo controller dùng service tìm kiếm nhanh. */
    public GlobalSearchController(GlobalSearchService searchService) {
        this.searchService = searchService;
    }

    /** Tìm sinh viên, phòng, khoản thu, yêu cầu, thiết bị theo từ khóa; mỗi nhóm vài kết quả đầu. */
    @ReadRateLimit(key = "search.global", maxRequests = 10)
    @PostMapping("/global")
    public ResponseEntity<GlobalSearchResponse> search(@Valid @RequestBody GlobalSearchRequest request) {
        return ResponseEntity.ok(searchService.search(request));
    }
}
