package fit.se.smartdormitorymanagementsystemserver.observability;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Bounded, best-effort telemetry. Neither queue pressure nor Mongo outages block admission. */
@Service
public class ObservabilityEventWriter {
    private static final Logger LOGGER = LoggerFactory.getLogger(ObservabilityEventWriter.class);
    private final ObservabilityProperties properties;
    private final Optional<ObservabilityMongoStore> store;
    private final MeterRegistry metrics;
    private final BlockingQueue<Document> queue;
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicReference<String> redisState = new AtomicReference<>("UNKNOWN");
    private ScheduledExecutorService executor;
    private volatile boolean storeFailure;

    /** Tạo bộ ghi sự kiện dùng cấu hình, kho MongoDB (nếu bật) và bộ đo metric. */
    public ObservabilityEventWriter(ObservabilityProperties properties,
            Optional<ObservabilityMongoStore> store, MeterRegistry metrics) {
        this.properties = properties;
        this.store = store;
        this.metrics = metrics;
        this.queue = new ArrayBlockingQueue<>(properties.getQueueCapacity());
    }

    /** Bắt đầu luồng nền định kỳ gom sự kiện trong hàng đợi và ghi vào MongoDB. */
    @PostConstruct
    void start() {
        if (!properties.isEnabled() || store.isEmpty()) return;
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "observability-event-writer");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::flush, 0, properties.getFlushIntervalMillis(), TimeUnit.MILLISECONDS);
    }

    /** Ghi sự kiện một request bị chặn vì vượt giới hạn (id người dùng được băm). */
    public void blocked(String userId, String method, String apiKey, String route,
            long retryAfterSeconds, String requestId) {
        if (!properties.isEnabled()) return;
        Instant now = Instant.now();
        long bucket = now.getEpochSecond() / properties.getAggregationSeconds();
        String identity = String.join("|", properties.getEnvironment(), properties.getInstance(),
                userId, method, apiKey, Long.toString(bucket));
        Document event = event("BLOCKED", apiKey, method, now)
                .append("_id", hash(identity)).append("userId", ObservabilitySanitizer.text(userId, 100))
                .append("route", ObservabilitySanitizer.text(route, 250))
                .append("requestId", requestId).append("retryAfterSeconds", retryAfterSeconds)
                .append("message", "Yêu cầu tải danh sách vượt hạn mức; các lượt gần nhau được tổng hợp.");
        enqueue(event);
    }

    /** Ghi sự kiện Redis mất/khôi phục kết nối (chỉ khi trạng thái thay đổi). */
    public void redisAvailability(boolean up, String apiKey, String method) {
        String state = up ? "UP" : "DOWN";
        String previous = redisState.getAndSet(state);
        if (!properties.isEnabled() || state.equals(previous) || up && "UNKNOWN".equals(previous)) return;
        Document event = event(up ? "REDIS_RECOVERED" : "REDIS_UNAVAILABLE", apiKey, method, Instant.now())
                .append("_id", UUID.randomUUID().toString())
                .append("requestId", UUID.randomUUID().toString())
                .append("retryAfterSeconds", 0L)
                .append("message", up ? "Kết nối Redis đã phục hồi." : "Không thể kết nối hoặc thực thi lệnh Redis.");
        enqueue(event);
    }

    /** Tài liệu sự kiện cơ bản: loại, thời điểm, API, phương thức, môi trường. */
    private Document event(String type, String apiKey, String method, Instant now) {
        return new Document("eventType", type)
                .append("occurredAt", Date.from(now)).append("lastOccurredAt", Date.from(now))
                .append("expiresAt", Date.from(now.plusSeconds(properties.getRetentionDays() * 86400L)))
                .append("environment", ObservabilitySanitizer.text(properties.getEnvironment(), 100))
                .append("instance", ObservabilitySanitizer.text(properties.getInstance(), 100))
                .append("apiKey", ObservabilitySanitizer.text(apiKey, 120))
                .append("httpMethod", ObservabilitySanitizer.text(method, 20)).append("count", 1L);
    }

    /** Đưa sự kiện vào hàng đợi; đầy thì bỏ và đếm số bị bỏ. */
    private void enqueue(Document event) {
        if (!queue.offer(event)) drop(1);
    }

    /** Đếm số sự kiện bị bỏ (hàng đợi đầy hoặc ghi lỗi). */
    private void drop(long count) {
        dropped.addAndGet(count);
        metrics.counter("observability.events.dropped").increment(count);
    }

    /** Public to support a deterministic integration test without starting a scheduler. */
    public synchronized void flush() {
        if (!properties.isEnabled() || store.isEmpty()) return;
        var batch = new ArrayList<Document>();
        try {
            store.get().ensureIndexes();
            queue.drainTo(batch, properties.getBatchSize());
            var groups = new LinkedHashMap<String, Document>();
            for (Document event : batch) {
                Document previous = groups.putIfAbsent(event.getString("_id"), event);
                if (previous != null) {
                    previous.put("count", previous.getLong("count") + 1);
                    previous.put("lastOccurredAt", event.getDate("lastOccurredAt"));
                    previous.put("retryAfterSeconds", Math.max(previous.getLong("retryAfterSeconds"), event.getLong("retryAfterSeconds")));
                }
            }
            store.get().writeAggregates(new ArrayList<>(groups.values()));
            if (storeFailure) LOGGER.info("Observability event storage recovered");
            storeFailure = false;
        } catch (RuntimeException failure) {
            // Do not retry ambiguous writes: counters could otherwise be incremented twice.
            drop(batch.size());
            if (!storeFailure) LOGGER.warn("Cannot persist operational events; bounded queue/drop metrics remain available. Reason: {}",
                    ObservabilitySanitizer.text(failure.getMessage(), 500));
            storeFailure = true;
        }
    }

    /** Số sự kiện đang chờ ghi. */
    public int queuedEvents() { return queue.size(); }
    /** Tổng số sự kiện đã bị bỏ. */
    public long droppedEvents() { return dropped.get(); }

    /** Dừng luồng ghi nền khi tắt ứng dụng. */
    @PreDestroy
    void stop() {
        if (executor != null) executor.shutdownNow();
    }

    /** Băm SHA-256 để không lưu id người dùng dạng gốc. */
    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
