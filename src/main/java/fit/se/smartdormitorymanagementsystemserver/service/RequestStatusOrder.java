package fit.se.smartdormitorymanagementsystemserver.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

final class RequestStatusOrder {
    private RequestStatusOrder() {}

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
