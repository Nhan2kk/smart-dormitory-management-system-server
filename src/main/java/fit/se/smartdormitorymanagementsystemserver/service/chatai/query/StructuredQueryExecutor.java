package fit.se.smartdormitorymanagementsystemserver.service.chatai.query;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry.QueryableField;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CommonAbstractCriteria;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chạy truy vấn có cấu trúc đã kiểm tra bằng JPA Criteria. Luôn áp phạm vi sinh viên, bỏ hồ sơ đã xóa mềm, đếm
 * tổng trên toàn bộ dữ liệu khớp lọc (độc lập với giới hạn số dòng) và đặt timeout cho mọi câu truy vấn.
 */
@Component
public class StructuredQueryExecutor {
    /** Kết quả truy vấn: tổng, giá trị tổng hợp, các dòng hoặc nhóm, có bị cắt bớt không. */
    public record Result(
            String entity,
            long total,
            String aggregation,
            Object value,
            List<Map<String, Object>> rows,
            List<Map<String, Object>> groups,
            boolean truncated) {}

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int QUERY_TIMEOUT_MS = 3000;

    private final EntityManager entityManager;
    private final StructuredQueryValidator validator;

    /** Tạo bộ chạy truy vấn có cấu trúc bằng Criteria API. */
    public StructuredQueryExecutor(EntityManager entityManager, StructuredQueryValidator validator) {
        this.entityManager = entityManager;
        this.validator = validator;
    }

    /** Kiểm tra truy vấn theo quyền người hỏi rồi chạy: liệt kê, đếm, tổng hợp hoặc nhóm. */
    @Transactional(readOnly = true)
    public Result execute(StructuredQuerySpec spec, ChatAiCaller caller) {
        ChatAiQueryableRegistry.Entity entity = validator.validate(spec, caller);
        long total = count(spec, entity, caller);
        if ("list".equals(spec.aggregation())) return list(spec, entity, caller, total);

        Object value = aggregate(spec, entity, caller);
        if (spec.groupBy() == null) {
            return new Result(spec.entity(), total, spec.aggregation(), wire(value), List.of(), List.of(), false);
        }
        return grouped(spec, entity, caller, total, value);
    }

    /** Đếm bản ghi thỏa điều kiện. */
    private long count(StructuredQuerySpec spec, ChatAiQueryableRegistry.Entity entity, ChatAiCaller caller) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<?> root = query.from(entity.entityClass());
        query.select(cb.countDistinct(root)).where(predicates(spec, entity, caller, root, query));
        return withTimeout(query).getSingleResult();
    }

    /** Liệt kê bản ghi (các trường được phép) theo sắp xếp và giới hạn. */
    private Result list(
            StructuredQuerySpec spec, ChatAiQueryableRegistry.Entity entity, ChatAiCaller caller, long total) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<?> root = query.from(entity.entityClass());
        PathResolver paths = new PathResolver(root);
        List<QueryableField> fields = entity.fields().stream().filter(field -> !field.sensitive()).toList();
        query.multiselect(fields.stream()
                .map(field -> (Selection<?>) paths.get(field.path()).alias(field.name()))
                .toArray(Selection<?>[]::new));
        query.where(predicates(spec, entity, caller, root, query));
        Path<?> sort = paths.get(entity.field(spec.sortBy() == null ? "id" : spec.sortBy()).path());
        query.orderBy("desc".equals(spec.sortDir()) ? cb.desc(sort) : cb.asc(sort));

        List<Map<String, Object>> rows = withTimeout(query).setMaxResults(spec.limit()).getResultList().stream()
                .map(tuple -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    fields.forEach(field -> row.put(field.name(), wire(tuple.get(field.name()))));
                    return row;
                })
                .toList();
        return new Result(spec.entity(), total, "list", null, rows, List.of(), total > rows.size());
    }

    /** Giá trị tổng hợp (count/sum/avg/min/max) trên toàn bộ bản ghi thỏa điều kiện. */
    private Object aggregate(StructuredQuerySpec spec, ChatAiQueryableRegistry.Entity entity, ChatAiCaller caller) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object> query = cb.createQuery(Object.class);
        Root<?> root = query.from(entity.entityClass());
        query.select(aggregation(spec, entity, root, new PathResolver(root)));
        query.where(predicates(spec, entity, caller, root, query));
        Object result = withTimeout(query).getSingleResult();
        return result == null && "sum".equals(spec.aggregation()) ? BigDecimal.ZERO : result;
    }

    /** Tổng hợp theo nhóm của một trường. */
    private Result grouped(
            StructuredQuerySpec spec,
            ChatAiQueryableRegistry.Entity entity,
            ChatAiCaller caller,
            long total,
            Object value) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<?> root = query.from(entity.entityClass());
        PathResolver paths = new PathResolver(root);
        Path<?> group = paths.get(entity.field(spec.groupBy()).path());
        query.multiselect(group.alias("group"), aggregation(spec, entity, root, paths).alias("value"));
        query.where(predicates(spec, entity, caller, root, query));
        query.groupBy(group);
        query.orderBy("desc".equals(spec.sortDir()) ? cb.desc(group) : cb.asc(group));

        // Lấy dư một nhóm để biết danh sách nhóm có bị cắt hay không.
        List<Tuple> tuples = withTimeout(query).setMaxResults(spec.limit() + 1).getResultList();
        List<Map<String, Object>> groups = tuples.stream()
                .limit(spec.limit())
                .map(tuple -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("group", wire(tuple.get("group")));
                    row.put("value", wire(tuple.get("value")));
                    return row;
                })
                .toList();
        return new Result(
                spec.entity(), total, spec.aggregation(), wire(value), List.of(), groups, tuples.size() > spec.limit());
    }

    /** Biểu thức tổng hợp tương ứng phép yêu cầu. */
    @SuppressWarnings("unchecked")
    private Expression<?> aggregation(
            StructuredQuerySpec spec, ChatAiQueryableRegistry.Entity entity, Root<?> root, PathResolver paths) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        if ("count".equals(spec.aggregation())) return cb.countDistinct(root);
        Expression<? extends Number> value = (Expression<? extends Number>) paths.get(entity.field(spec.field()).path());
        return switch (spec.aggregation()) {
            case "sum" -> cb.sum(value);
            case "avg" -> cb.avg(value);
            case "min" -> cb.min(value);
            case "max" -> cb.max(value);
            default -> throw new ChatAiToolException("Phép gộp không hợp lệ");
        };
    }

    // ---------------------------------------------------------------- Điều kiện

    /** Điều kiện lọc của truy vấn cộng phạm vi bắt buộc theo người hỏi (sinh viên chỉ thấy dữ liệu của mình). */
    private Predicate[] predicates(
            StructuredQuerySpec spec,
            ChatAiQueryableRegistry.Entity entity,
            ChatAiCaller caller,
            Root<?> root,
            CommonAbstractCriteria query) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        PathResolver paths = new PathResolver(root);
        List<Predicate> predicates = new ArrayList<>();
        if (User.class.isAssignableFrom(entity.entityClass())) predicates.add(cb.isNull(root.get("deletedAt")));
        if (caller.role() == UserRole.STUDENT) predicates.addAll(studentScope(entity, caller, root, query, paths));
        for (Filter filter : spec.filters()) {
            predicates.add(filter(filter, paths.get(entity.field(filter.field()).path())));
        }
        return predicates.toArray(Predicate[]::new);
    }

    /** Phạm vi bắt buộc khi sinh viên hỏi; sinh viên không bao giờ thấy dữ liệu ngoài phạm vi của mình. */
    private List<Predicate> studentScope(
            ChatAiQueryableRegistry.Entity entity,
            ChatAiCaller caller,
            Root<?> root,
            CommonAbstractCriteria query,
            PathResolver paths) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        ChatAiQueryableRegistry.StudentScope scope = entity.studentScope();
        if (scope == null) throw new ChatAiToolException("Không có quyền tra cứu dữ liệu này");
        return switch (scope) {
            case PUBLIC -> entity.entityClass() == RegistrationCampaign.class
                    ? List.of(cb.isNull(root.get("cancelledAt")))
                    : List.of();
            case SELF -> List.of(cb.equal(root.get("id"), caller.userId()));
            case OWN_ROOM -> List.of(root.get("id").in(currentRoomOf(caller, query)));
            case IN_OWN_ROOM -> List.of(root.get("room").get("id").in(currentRoomOf(caller, query)));
            case UTILITY_MEMBER -> List.of(cb.like(
                    cb.concat(cb.concat(",", root.get("memberIds")), ","), "%," + caller.userId() + ",%"));
            case OWNER -> List.of(cb.equal(paths.get(entity.ownerPath()), caller.userId()));
        };
    }

    /** Phòng sinh viên đang ở, lấy từ giường OCCUPIED của chính sinh viên. */
    private Subquery<String> currentRoomOf(ChatAiCaller caller, CommonAbstractCriteria query) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        Subquery<String> current = query.subquery(String.class);
        Root<Bed> bed = current.from(Bed.class);
        current.select(bed.get("room").get("id")).where(
                cb.equal(bed.get("student").get("id"), caller.userId()),
                cb.equal(bed.get("status"), BedStatus.OCCUPIED));
        return current;
    }

    /** Điều kiện cho một bộ lọc theo toán tử và kiểu trường. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Predicate filter(Filter filter, Path<?> path) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        Class<?> type = path.getJavaType();
        Object value = filter.value();
        Expression comparable = path;
        return switch (filter.op()) {
            case "is_null" -> Boolean.parseBoolean(String.valueOf(value)) ? cb.isNull(path) : cb.isNotNull(path);
            case "eq" -> cb.equal(path, convert(type, value, false));
            case "ne" -> cb.notEqual(path, convert(type, value, false));
            case "contains" -> cb.like(cb.lower(path.as(String.class)), containsPattern(value), '\\');
            case "in" -> {
                CriteriaBuilder.In<Object> in = cb.in((Expression<Object>) path);
                for (Object item : (List<?>) value) in.value(convert(type, item, false));
                yield in;
            }
            case "gte" -> cb.greaterThanOrEqualTo(comparable, (Comparable) convert(type, value, false));
            case "lte" -> cb.lessThanOrEqualTo(comparable, (Comparable) convert(type, value, true));
            case "between" -> {
                List<?> bounds = (List<?>) value;
                yield cb.between(
                        comparable,
                        (Comparable) convert(type, bounds.get(0), false),
                        (Comparable) convert(type, bounds.get(1), true));
            }
            default -> throw new ChatAiToolException("Toán tử không hợp lệ");
        };
    }

    // ---------------------------------------------------------------- Chuyển kiểu

    /**
     * Đổi giá trị chuỗi của model sang kiểu của trường. Ngày (yyyy-MM-dd) so với cột thời điểm dùng đầu ngày giờ
     * Việt Nam cho cận dưới và cuối ngày cho cận trên ({@code upperBound}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object convert(Class<?> type, Object value, boolean upperBound) {
        String text = String.valueOf(value);
        try {
            if (type.isEnum()) return Enum.valueOf((Class<Enum>) type, text.toUpperCase(Locale.ROOT));
            if (type == String.class) return text;
            if (type == boolean.class || type == Boolean.class) return Boolean.valueOf(text);
            if (type == int.class || type == Integer.class) return new BigDecimal(text).intValueExact();
            if (type == long.class || type == Long.class) return new BigDecimal(text).longValueExact();
            if (type == double.class || type == Double.class) {
                double number = Double.parseDouble(text);
                if (!Double.isFinite(number)) throw new IllegalArgumentException();
                return number;
            }
            if (type == BigDecimal.class) return new BigDecimal(text);
            if (type == LocalDate.class) return LocalDate.parse(text);
            OffsetDateTime timestamp = text.length() == 10 ? dayBoundary(text, upperBound) : OffsetDateTime.parse(text);
            if (type == OffsetDateTime.class) return timestamp;
            if (type == Instant.class) return timestamp.toInstant();
        } catch (RuntimeException e) {
            throw new ChatAiToolException("Giá trị lọc sai kiểu hoặc mã trạng thái không hợp lệ");
        }
        throw new ChatAiToolException("Kiểu trường không được phép");
    }

    /** Đầu hoặc cuối ngày (giờ Việt Nam) của một ngày dạng chuỗi. */
    private static OffsetDateTime dayBoundary(String date, boolean upperBound) {
        LocalDate day = LocalDate.parse(date);
        return upperBound
                ? day.plusDays(1).atStartOfDay(VIETNAM).minusNanos(1).toOffsetDateTime()
                : day.atStartOfDay(VIETNAM).toOffsetDateTime();
    }

    /** Escape ký tự đại diện của LIKE để giá trị của model chỉ được so khớp như văn bản. */
    private static String containsPattern(Object value) {
        String escaped = String.valueOf(value).toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** Giá trị dạng gửi model (enum thành tên, thời gian thành chuỗi). */
    private static Object wire(Object value) {
        if (value instanceof Enum<?> enumValue) return enumValue.name();
        if (value instanceof TemporalAccessor) return value.toString();
        return value;
    }

    /** Truy vấn có giới hạn thời gian chạy. */
    private <T> TypedQuery<T> withTimeout(CriteriaQuery<T> query) {
        return entityManager.createQuery(query).setHint("jakarta.persistence.query.timeout", QUERY_TIMEOUT_MS);
    }

    /** Dựng đường dẫn "a.b.c" bằng LEFT join, dùng lại join đã tạo trong cùng một câu truy vấn. */
    private static final class PathResolver {
        private final Root<?> root;
        private final Map<String, From<?, ?>> joins = new HashMap<>();

        /** Bộ giải đường dẫn thuộc tính, tái dùng join đã tạo. */
        PathResolver(Root<?> root) {
            this.root = root;
        }

        /** Thuộc tính theo đường dẫn dạng a.b.c (join khi cần). */
        Path<?> get(String path) {
            String[] parts = path.split("\\.");
            From<?, ?> parent = root;
            StringBuilder key = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                key.append(parts[i]).append('.');
                From<?, ?> current = parent;
                String part = parts[i];
                parent = joins.computeIfAbsent(key.toString(), ignored -> current.join(part, JoinType.LEFT));
            }
            return parent.get(parts[parts.length - 1]);
        }
    }
}
