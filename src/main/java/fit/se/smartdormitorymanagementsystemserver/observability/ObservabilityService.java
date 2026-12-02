package fit.se.smartdormitorymanagementsystemserver.observability;

import static com.mongodb.client.model.Filters.*;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.observability.ObservabilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimitProperties;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Đọc sự kiện giới hạn tần suất, log Redis và tình trạng các nguồn giám sát. */
@Service
public class ObservabilityService {
    private static final Set<String> EVENT_TYPES = Set.of("REDIS_UNAVAILABLE", "REDIS_RECOVERED");
    private static final Set<String> LEVELS = Set.of("DEBUG", "INFO", "WARN", "ERROR", "UNKNOWN");
    /** Khóa cột bảng sự kiện / bảng log Redis → trường trong MongoDB. */
    private static final Map<String, String> EVENT_SORT =
            Map.of("time", "occurredAt", "type", "eventType", "api", "apiKey", "detail", "message");
    private static final Map<String, String> LOG_SORT =
            Map.of("time", "occurredAt", "level", "level", "instance", "instance", "message", "message");
    private final Optional<ObservabilityMongoStore> store;
    private final ObservabilityProperties properties;
    private final ReadRateLimitProperties rateLimit;
    private final ObservabilityEventWriter writer;
    private final StringRedisTemplate redis;
    private final HttpClient collectorClient = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500)).build();

    /** Tạo service dùng kho MongoDB, cấu hình, bộ ghi sự kiện và Redis. */
    public ObservabilityService(Optional<ObservabilityMongoStore> store, ObservabilityProperties properties,
            ReadRateLimitProperties rateLimit, ObservabilityEventWriter writer, StringRedisTemplate redis) {
        this.store = store;
        this.properties = properties;
        this.rateLimit = rateLimit;
        this.writer = writer;
        this.redis = redis;
    }

    /** Sự kiện giới hạn tần suất theo bộ lọc (thời gian, loại, API), phân trang. */
    public PageResponse<RateLimitEvent> events(Search input) {
        var query = query(input, false);
        var source = requiredStore();
        try {
            var content = source.search(ObservabilityMongoStore.EVENTS, query.filter(), query.sort(), query.page(), query.size())
                    .stream().map(this::event).toList();
            return page(content, query, source.count(ObservabilityMongoStore.EVENTS, query.filter()));
        } catch (RuntimeException failure) { throw storageUnavailable(); }
    }

    /** Log Redis theo bộ lọc (thời gian, mức log, từ khóa), phân trang. */
    public PageResponse<RedisLog> redisLogs(Search input) {
        var query = query(input, true);
        var source = requiredStore();
        try {
            var content = source.search(
                    ObservabilityMongoStore.REDIS_LOGS, query.filter(), query.sort(), query.page(), query.size())
                    .stream().map(this::redisLog).toList();
            return page(content, query, source.count(ObservabilityMongoStore.REDIS_LOGS, query.filter()));
        } catch (RuntimeException failure) { throw storageUnavailable(); }
    }

    /** Tình trạng Redis, kho MongoDB, bộ thu log và hàng đợi sự kiện. */
    public Status status() {
        Instant now = Instant.now();
        if (!properties.isEnabled()) {
            var disabled = new SourceStatus("DISABLED", now, "Giám sát đang tắt trong cấu hình môi trường.");
            return new Status(now, false, rateLimit.isEnabled(), properties.getEnvironment(), properties.getInstance(),
                    properties.getRetentionDays(), disabled, disabled, disabled, false, 0, 0, null, null);
        }
        SourceStatus redisStatus;
        try (var connection = Objects.requireNonNull(redis.getConnectionFactory()).getConnection()) {
            if (!"PONG".equals(connection.ping())) throw new IllegalStateException("Redis ping failed");
            writer.redisAvailability(true, null, null);
            redisStatus = new SourceStatus("UP", now, "Kết nối Redis hoạt động.");
        } catch (RuntimeException failure) {
            writer.redisAvailability(false, null, null);
            redisStatus = new SourceStatus("DOWN", now, "Không thể kết nối Redis.");
        }
        Instant lastEvent = null;
        Instant lastLog = null;
        SourceStatus storageStatus;
        try {
            var source = requiredStore();
            source.ping();
            Instant cutoff = now.minusSeconds(properties.getRetentionDays() * 86400L);
            lastEvent = source.latest(ObservabilityMongoStore.EVENTS, properties.getEnvironment(), cutoff);
            lastLog = source.latest(ObservabilityMongoStore.REDIS_LOGS, properties.getEnvironment(), cutoff);
            storageStatus = new SourceStatus(source.indexesReady() ? "UP" : "DEGRADED", now,
                    source.indexesReady() ? "Kho lịch sử log hoạt động." : "Kho log kết nối được nhưng chính sách tự xóa chưa sẵn sàng.");
        } catch (RuntimeException failure) {
            storageStatus = new SourceStatus("DOWN", now, "Chưa đọc được kho lịch sử log.");
        }
        return new Status(now, true, rateLimit.isEnabled(), properties.getEnvironment(), properties.getInstance(),
                properties.getRetentionDays(), redisStatus, storageStatus, collectorStatus(now),
                store.map(ObservabilityMongoStore::indexesReady).orElse(false), writer.queuedEvents(), writer.droppedEvents(), lastEvent, lastLog);
    }

    /** Tình trạng bộ thu log Fluentd qua endpoint giám sát của nó. */
    private SourceStatus collectorStatus(Instant now) {
        String url = properties.getCollectorStatusUrl();
        if (url == null || url.isBlank()) return new SourceStatus("NOT_CONFIGURED", now, "Chưa cấu hình bộ thu log Redis.");
        try {
            var response = collectorClient.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(800)).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body().length() > 100000) throw new IllegalStateException();
            List<Document> plugins = Document.parse(response.body()).getList("plugins", Document.class);
            Document output = plugins == null ? null : plugins.stream()
                    .filter(plugin -> "redis_mongo".equals(plugin.getString("plugin_id"))).findFirst().orElse(null);
            if (output == null) return new SourceStatus("DEGRADED", now, "Bộ thu đang chạy nhưng thiếu đích ghi log Redis.");
            // retry_count is cumulative; only a nonempty retry object means it is currently retrying.
            boolean retrying = output.get("retry") instanceof Document retry && !retry.isEmpty();
            return new SourceStatus(retrying ? "DEGRADED" : "UP", now,
                    retrying ? "Bộ thu đang thử ghi lại; lịch sử có thể cập nhật chậm." : "Bộ thu log Redis hoạt động.");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new SourceStatus("UNKNOWN", now, "Lần kiểm tra bộ thu bị gián đoạn.");
        } catch (Exception failure) {
            return new SourceStatus("DOWN", now, "Không truy cập được bộ thu log; Redis có thể vẫn hoạt động.");
        }
    }

    /** Kiểm tra và dựng bộ lọc MongoDB từ yêu cầu tìm kiếm (giới hạn khoảng thời gian, kích thước trang). */
    private QuerySpec query(Search input, boolean logs) {
        Search request = input == null ? Search.defaults() : input;
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(properties.getRetentionDays() * 86400L);
        Instant from = request.from() == null ? now.minusSeconds(86400) : request.from();
        Instant to = request.to() == null ? now : request.to();
        if (from.isBefore(cutoff)) from = cutoff;
        if (to.isAfter(now)) to = now;
        if (from.isAfter(to)) throw new ApiException(HttpStatus.BAD_REQUEST, "Khoảng thời gian không hợp lệ hoặc đã ngoài thời hạn lưu log.");
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 20 : request.size();
        if (page < 0 || page > 10000 || size < 1 || size > 500) throw new ApiException(HttpStatus.BAD_REQUEST, "Phân trang log không hợp lệ.");
        var filters = new ArrayList<Bson>(List.of(eq("environment", properties.getEnvironment()),
                gte("occurredAt", Date.from(from)), lte("occurredAt", Date.from(to))));
        addExact(filters, "instance", request.instance());
        if (logs) {
            addEnum(filters, "level", request.level(), LEVELS);
        } else {
            addExact(filters, "apiKey", request.apiKey());
            // Chỉ trả sự kiện kết nối Redis; bản ghi 429 (BLOCKED) cũ còn trong kho cho tới khi hết hạn bị ẩn.
            filters.add(in("eventType", EVENT_TYPES));
            addEnum(filters, "eventType", request.eventType(), EVENT_TYPES);
        }
        if (request.keyword() != null && !request.keyword().isBlank()) {
            if (request.keyword().length() > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "Từ khóa quá dài.");
            var pattern = Pattern.compile(Pattern.quote(request.keyword().trim()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            filters.add(logs ? regex("message", pattern) : or(regex("apiKey", pattern), regex("message", pattern)));
        }
        return new QuerySpec(and(filters), sort(request, logs ? LOG_SORT : EVENT_SORT), page, size);
    }

    /** Thứ tự theo cột bảng; mặc định mới nhất trước. Khóa hoặc chiều lạ trả 400. */
    private Bson sort(Search request, Map<String, String> columns) {
        if (request.sortBy() == null || request.sortBy().isBlank()) {
            return com.mongodb.client.model.Sorts.descending("occurredAt", "_id");
        }
        String field = columns.get(request.sortBy());
        if (field == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        String direction = request.sortDirection() == null ? "asc" : request.sortDirection();
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
        return direction.equalsIgnoreCase("desc")
                ? com.mongodb.client.model.Sorts.descending(field, "_id")
                : com.mongodb.client.model.Sorts.ascending(field, "_id");
    }

    /** Thêm điều kiện bằng nếu giá trị có. */
    private void addExact(List<Bson> filters, String field, String value) {
        if (value != null && !value.isBlank()) filters.add(eq(field, value.trim()));
    }

    /** Thêm điều kiện theo giá trị trong danh sách cho phép; sai giá trị trả 400. */
    private void addEnum(List<Bson> filters, String field, String value, Set<String> allowed) {
        if (value == null || value.isBlank()) return;
        if (!allowed.contains(value)) throw new ApiException(HttpStatus.BAD_REQUEST, "Loại log hoặc mức log không hợp lệ.");
        filters.add(eq(field, value));
    }

    /** Chuyển bản ghi MongoDB thành sự kiện trả về (đã làm sạch chuỗi). */
    private RateLimitEvent event(Document row) {
        return new RateLimitEvent(id(row), instant(row, "occurredAt"),
                text(row, "environment", 100), text(row, "instance", 100), text(row, "eventType", 40),
                text(row, "apiKey", 120), text(row, "httpMethod", 20), text(row, "message", 4000));
    }

    /** Chuyển bản ghi MongoDB thành log Redis trả về (đã làm sạch chuỗi). */
    private RedisLog redisLog(Document row) {
        return new RedisLog(id(row), instant(row, "occurredAt"), text(row, "environment", 100),
                text(row, "instance", 100), text(row, "level", 20), text(row, "source", 20), text(row, "message", 4000));
    }

    /** Id bản ghi dạng chuỗi. */
    private String id(Document row) { return Objects.toString(row.get("_id"), ""); }
    /** Trường chuỗi đã làm sạch và cắt độ dài. */
    private String text(Document row, String field, int max) { return ObservabilitySanitizer.text(Objects.toString(row.get(field), null), max); }
    /** Trường số; không phải số thì 0. */
    /** Trường thời gian; không phải ngày thì null. */
    private Instant instant(Document row, String field) { return row.get(field) instanceof Date value ? value.toInstant() : null; }

    /** Đóng gói kết quả thành trang. */
    private <T> PageResponse<T> page(List<T> content, QuerySpec query, long total) {
        int pages = (int) Math.ceil(total / (double) query.size());
        return new PageResponse<>(content, query.page(), query.size(), total, pages, query.page() == 0, query.page() + 1 >= pages);
    }

    /** Kho MongoDB giám sát; giám sát tắt hoặc chưa kết nối thì trả 503. */
    private ObservabilityMongoStore requiredStore() {
        if (!properties.isEnabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Giám sát đang tắt.", "OBSERVABILITY_DISABLED", null);
        return store.orElseThrow(this::storageUnavailable);
    }

    /** Lỗi 503 khi không đọc được kho lịch sử log. */
    private ApiException storageUnavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Tạm thời không thể đọc lịch sử log.", "OBSERVABILITY_STORAGE_UNAVAILABLE", null);
    }

    /** Bộ lọc và phân trang đã kiểm tra. */
    private record QuerySpec(Bson filter, Bson sort, int page, int size) {}
}
