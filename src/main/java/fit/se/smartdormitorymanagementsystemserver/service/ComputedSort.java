package fit.se.smartdormitorymanagementsystemserver.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/**
 * Sắp xếp danh sách theo cột tính toán (đếm bản ghi con, tỉ lệ, trạng thái suy ra...) không phải
 * thuộc tính của entity. Khóa cột thường vẫn đi qua {@link ListSort}; khóa tính toán được gắn
 * {@code ORDER BY <biểu thức>, id} vào truy vấn danh sách (truy vấn đếm tổng bỏ qua).
 *
 * @param <T> entity gốc của danh sách
 */
public final class ComputedSort<T> {

    /** Biểu thức giá trị dùng để sắp xếp, dựng trên truy vấn đang chạy. */
    @FunctionalInterface
    public interface Value<T> {
        /** Biểu thức so sánh cho một dòng {@code root}. */
        Expression<?> of(Root<T> root, CriteriaQuery<?> query, CriteriaBuilder cb);
    }

    /** Điều kiện lọc (đã kèm sắp xếp tính toán nếu có) và phân trang để gọi {@code findAll}. */
    public record Plan<T>(Specification<T> specification, Pageable pageable) {}

    private final Map<String, Value<T>> values = new HashMap<>();

    /** Đăng ký một khóa cột tính toán. */
    public ComputedSort<T> with(String sortBy, Value<T> value) {
        values.put(sortBy, value);
        return this;
    }

    /**
     * Khóa thuộc cột tính toán thì gắn ORDER BY vào điều kiện và phân trang không sắp xếp; ngược lại
     * giữ nguyên điều kiện và dùng {@code columnSort} (sắp xếp theo thuộc tính, có kiểm tra khóa).
     */
    public Plan<T> plan(Specification<T> specification, int page, int size, String sortBy, String direction,
            Supplier<Sort> columnSort) {
        Value<T> value = sortBy == null ? null : values.get(sortBy);
        if (value == null) {
            return new Plan<>(specification, PageRequest.of(page, size, columnSort.get()));
        }
        boolean descending = ListSort.direction(direction).isDescending();
        Specification<T> ordered = specification.and((root, query, cb) -> {
            if (!isCountQuery(query)) {
                Expression<?> expression = value.of(root, query, cb);
                query.orderBy(descending ? cb.desc(expression) : cb.asc(expression), cb.asc(root.get("id")));
            }
            return cb.conjunction();
        });
        return new Plan<>(ordered, PageRequest.of(page, size));
    }

    /** Truy vấn đếm tổng số dòng của trang (không cần sắp xếp). */
    private static boolean isCountQuery(CriteriaQuery<?> query) {
        Class<?> type = query.getResultType();
        return type == Long.class || type == long.class;
    }
}
