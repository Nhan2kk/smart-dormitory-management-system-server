package fit.se.smartdormitorymanagementsystemserver.dto.search;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu tìm kiếm nhanh toàn hệ thống (ô tìm kiếm trên thanh đầu trang).
 *
 * @param keyword từ khóa, tối thiểu 2 ký tự
 * @param limit   số kết quả tối đa mỗi nhóm (mặc định 5)
 */
public record GlobalSearchRequest(
        @NotBlank @Size(min = 2, max = 100) String keyword,
        @Min(1) @Max(10) Integer limit) {

    /** Số kết quả mỗi nhóm sau khi áp mặc định. */
    public int limitOrDefault() {
        return limit == null ? 5 : limit;
    }
}
