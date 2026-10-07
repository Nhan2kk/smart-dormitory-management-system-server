package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.Pattern;

/**
 * Bộ lọc giống màn danh sách; xuất toàn bộ sinh viên khớp lọc (không phân trang).
 * {@code accentColor} là màu sidebar người dùng đang chọn để tô tiêu đề file.
 */
public record StudentExportRequest(
        String keyword,
        String faculty,
        String course,
        String roomNumber,
        String residencyStatus,
        String sortBy,
        String sortDirection,
        @Pattern(regexp = "^(#[0-9a-fA-F]{6})?$", message = "Màu không hợp lệ") String accentColor) {}
