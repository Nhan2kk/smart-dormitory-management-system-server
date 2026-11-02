package fit.se.smartdormitorymanagementsystemserver.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

/** Sắp xếp yêu cầu theo thứ tự ưu tiên trạng thái. */
final class RequestStatusOrder {
    /** Lớp tiện ích, không tạo đối tượng. */
    private RequestStatusOrder() {}

    /** Điều kiện sắp xếp theo thứ tự trạng thái cho trước, rồi mới nhất trước (bỏ qua truy vấn đếm). */
    @SafeVarargs
    static <T, S extends Enum<S>> Specification<T> byPriority(S... statuses) {
        return (root, query, cb) -> {
            // Count queries must not include ordering; apply priority before pagination.
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                CriteriaBuilder.SimpleCase<S, Integer> priority = cb.selectCase(root.get("status"));
                for (int index = 0; index < statuses.length; index++) {
                    priority.when(statuses[index], index);
                }
                query.orderBy(cb.asc(priority.otherwise(statuses.length)),
                        cb.desc(root.get("submittedAt")), cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }
}
