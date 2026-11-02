package fit.se.smartdormitorymanagementsystemserver.dto.common;

import java.util.List;
import org.springframework.data.domain.Page;

/** Một trang kết quả kèm tổng số và thông tin phân trang. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    /** Tạo trang kết quả từ Page của Spring Data. */
    public static <T> PageResponse<T> from(Page<T> result) {
        return new PageResponse<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast());
    }
}
