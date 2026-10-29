package fit.se.smartdormitorymanagementsystemserver.observability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.observability.ObservabilityDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimitProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;

class ObservabilityTests {
    @Test
    void queueIsBoundedAndAggregationDoesNotPerformDatabaseIoOnTheRequestThread() {
        var properties = new ObservabilityProperties();
        properties.setQueueCapacity(16);
        var store = mock(ObservabilityMongoStore.class);
        var metrics = new SimpleMeterRegistry();
        var writer = new ObservabilityEventWriter(properties, Optional.of(store), metrics);
        for (int i = 0; i < 20; i++) writer.blocked("user", "POST", "rooms", "/rooms/search", 2, UUID.randomUUID().toString());
        assertEquals(16, writer.queuedEvents());
        assertEquals(4, writer.droppedEvents());
        verifyNoInteractions(store);
        writer.flush();
        @SuppressWarnings("unchecked") var argument = ArgumentCaptor.forClass((Class<List<Document>>) (Class<?>) List.class);
        verify(store).writeAggregates(argument.capture());
        assertEquals(16, argument.getValue().stream().mapToLong(row -> row.getLong("count")).sum());
        assertTrue(argument.getValue().stream().allMatch(row -> row.getDate("expiresAt").after(row.getDate("occurredAt"))));
        metrics.close();
    }

    @Test
    void redisOutageAndRecoveryAreRecordedOncePerStateTransition() {
        var writer = new ObservabilityEventWriter(new ObservabilityProperties(), Optional.empty(), new SimpleMeterRegistry());
        writer.redisAvailability(true, null, null);
        assertEquals(0, writer.queuedEvents());
        writer.redisAvailability(false, "rooms", "POST");
        writer.redisAvailability(false, "rooms", "POST");
        writer.redisAvailability(true, "rooms", "POST");
        writer.redisAvailability(true, null, null);
        assertEquals(2, writer.queuedEvents());
    }

    @Test
    void storageErrorsCannotChangeAdmissionAndAmbiguousBatchesAreNotReplayed() {
        var store = mock(ObservabilityMongoStore.class);
        doThrow(new IllegalStateException("isolated failure")).when(store).writeAggregates(anyList());
        var writer = new ObservabilityEventWriter(new ObservabilityProperties(), Optional.of(store), new SimpleMeterRegistry());
        writer.blocked("user", "POST", "rooms", "/rooms/search", 1, "request");
        assertDoesNotThrow(writer::flush);
        assertEquals(0, writer.queuedEvents());
        assertEquals(1, writer.droppedEvents());
    }

    @Test
    void credentialsAreRedactedAndHtmlRemainsInertText() {
        String result = ObservabilitySanitizer.text("password=example-secret Bearer example-token mongodb://user:pass@host/db <script>alert(1)</script>", 4000);
        assertFalse(result.contains("example-secret"));
        assertFalse(result.contains("example-token"));
        assertFalse(result.contains("user:pass"));
        assertTrue(result.contains("<script>"), "UI must render this as text rather than markup");
        assertEquals(100, ObservabilitySanitizer.text("x".repeat(20000), 100).length());
    }

    @Test
    void historyReadsHaveServerPaginationEnvironmentScopeAndLiteralKeywordMatchingWithoutRedis() {
        var properties = new ObservabilityProperties();
        properties.setEnvironment("test-env");
        var store = mock(ObservabilityMongoStore.class);
        when(store.search(anyString(), any(), anyInt(), anyInt())).thenReturn(List.of());
        var redis = mock(StringRedisTemplate.class);
        var service = new ObservabilityService(Optional.of(store), properties, new ReadRateLimitProperties(),
                mock(ObservabilityEventWriter.class), redis);
        var response = service.events(new Search(Instant.now().minusSeconds(30 * 86400L), null, 2, 50,
                "rooms", null, "BLOCKED", null, null, ".*"));
        assertEquals(2, response.page());
        assertEquals(50, response.size());
        var filter = ArgumentCaptor.forClass(Bson.class);
        verify(store).search(eq(ObservabilityMongoStore.EVENTS), filter.capture(), eq(2), eq(50));
        String query = filter.getValue().toString();
        assertTrue(query.contains("test-env"));
        assertTrue(query.contains("\\Q.*\\E"));
        verifyNoInteractions(redis);
        assertThrows(ApiException.class, () -> service.events(new Search(Instant.now(), Instant.now().minusSeconds(1), 0, 20, null, null, null, null, null, null)));
        assertEquals(500, service.events(new Search(null, null, 0, 500, null, null, null, null, null, null)).size());
        assertThrows(ApiException.class, () -> service.events(new Search(null, null, 0, 501, null, null, null, null, null, null)));
        assertThrows(ApiException.class, () -> service.redisLogs(new Search(null, null, 0, 20, null, null, null, "$where", null, null)));
    }

    @Test
    void collectorRecoveryUsesCurrentRetryStateRatherThanCumulativeFailureCount() throws Exception {
        var body = new AtomicReference<>("{\"plugins\":[{\"plugin_id\":\"redis_mongo\",\"retry_count\":99,\"retry\":{}}]}");
        var http = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/api/plugins.json", exchange -> {
            byte[] bytes = body.get().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        http.start();
        try {
            var properties = new ObservabilityProperties();
            properties.setCollectorStatusUrl("http://127.0.0.1:" + http.getAddress().getPort() + "/api/plugins.json");
            var store = mock(ObservabilityMongoStore.class);
            var service = new ObservabilityService(Optional.of(store), properties, new ReadRateLimitProperties(),
                    mock(ObservabilityEventWriter.class), mock(StringRedisTemplate.class));
            assertEquals("UP", service.status().collector().status());
            body.set("{\"plugins\":[{\"plugin_id\":\"redis_mongo\",\"retry\":{\"steps\":1}}]}");
            assertEquals("DEGRADED", service.status().collector().status());
        } finally { http.stop(0); }
    }
}
