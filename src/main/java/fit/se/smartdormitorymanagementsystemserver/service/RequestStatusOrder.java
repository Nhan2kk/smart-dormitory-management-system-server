package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

/** Sắp xếp yêu cầu theo thứ tự ưu tiên trạng thái, hoặc theo cột bảng mà người dùng bấm. */
final class RequestStatusOrder {
    /** Lớp tiện ích, không tạo đối tượng. */
    private RequestStatusOrder() {}

    /** Điều kiện sắp xếp theo thứ tự trạng thái cho trước, rồi mới nhất trước (bỏ qua truy vấn đếm). */
    @SafeVarargs
    static <T, S extends Enum<S>> Specification<T> byPriority(S... statuses) {
        return byRank("status", false, statuses);
    }

    /**
     * Sắp theo thứ tự hạng của một trường enum ({@code values[0]} đứng đầu khi tăng dần), rồi mới
     * nhất trước. Dùng cho cột trạng thái/mức ưu tiên, nơi thứ tự chữ cái của enum vô nghĩa.
     */
    @SafeVarargs
    static <T, S extends Enum<S>> Specification<T> byRank(String field, boolean descending, S... values) {
        return (root, query, cb) -> {
            // Count queries must not include ordering; apply priority before pagination.
            if (isRowQuery(query)) {
                CriteriaBuilder.SimpleCase<S, Integer> rank = cb.selectCase(root.get(field));
                for (int index = 0; index < values.length; index++) {
                    rank.when(values[index], index);
                }
                var expression = rank.otherwise(values.length);
                query.orderBy(descending ? cb.desc(expression) : cb.asc(expression),
                        cb.desc(root.get("submittedAt")), cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }

    /**
     * Sắp theo cột bảng: {@code sortBy} là khóa cột, {@code columns} ánh xạ khóa sang đường dẫn
     * thuộc tính (có thể lồng, ví dụ {@code bed.room.code}, nối trái để không mất dòng).
     */
    static <T> Specification<T> byColumn(String sortBy, String sortDirection, Map<String, String> columns) {
        String path = columns.get(sortBy);
        if (path == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        }
        boolean descending = isDescending(sortDirection);
        return (root, query, cb) -> {
            if (isRowQuery(query)) {
                var expression = path(root, path);
                Order primary = descending ? cb.desc(expression) : cb.asc(expression);
                query.orderBy(List.of(primary, cb.asc(root.get("id"))));
            }
            return cb.conjunction();
        };
    }

    /** {@code desc} (không phân biệt hoa thường) là giảm dần; {@code asc}/rỗng là tăng dần; khác thì lỗi 400. */
    static boolean isDescending(String sortDirection) {
        if (sortDirection == null || sortDirection.isBlank() || sortDirection.equalsIgnoreCase("asc")) {
            return false;
        }
        if (sortDirection.equalsIgnoreCase("desc")) {
            return true;
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
    }

    private static boolean isRowQuery(CriteriaQuery<?> query) {
        return query != null && query.getResultType() != Long.class && query.getResultType() != long.class;
    }

    /** Đường dẫn thuộc tính có thể lồng; các bước giữa là quan hệ được nối trái. */
    private static Path<Object> path(Root<?> root, String dotted) {
        String[] parts = dotted.split("\\.");
        From<?, ?> from = root;
        for (int index = 0; index < parts.length - 1; index++) {
            from = from.join(parts[index], JoinType.LEFT);
        }
        return from.get(parts[parts.length - 1]);
    }
}
