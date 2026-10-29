package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityEventWriter;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Only an explicitly supplied loopback test port is used. No .env, application context or FLUSHDB. */
@EnabledIfSystemProperty(named = "rate.limit.test.redis.port", matches = "\\d+")
class RedisReadRateLimiterIntegrationTests {
    private static LettuceConnectionFactory firstFactory;
    private static LettuceConnectionFactory secondFactory;
    private static StringRedisTemplate firstRedis;
    private static StringRedisTemplate secondRedis;
    private ReadRateLimitProperties properties;
    private SimpleMeterRegistry metrics;
    private RedisReadRateLimiter first;
    private RedisReadRateLimiter second;

    @BeforeAll
    static void connect() {
        firstFactory = factory();
        secondFactory = factory();
        firstRedis = new StringRedisTemplate(firstFactory);
        secondRedis = new StringRedisTemplate(secondFactory);
        try (var connection = firstFactory.getConnection()) {
            assertEquals("PONG", connection.ping());
        }
    }

    private static LettuceConnectionFactory factory() {
        int port = Integer.parseInt(System.getProperty("rate.limit.test.redis.port"));
        assertTrue(port > 0 && port <= 65535);
        var configuration = new RedisStandaloneConfiguration("127.0.0.1", port);
        var factory = new LettuceConnectionFactory(configuration,
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(3)).build());
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }

    @BeforeEach
    void setUp() {
        properties = new ReadRateLimitProperties();
        properties.setKeyPrefix("test:sdms:read-rate-limit:" + UUID.randomUUID() + ":");
        metrics = new SimpleMeterRegistry();
        first = new RedisReadRateLimiter(firstRedis, properties, metrics, mock(ObservabilityEventWriter.class));
        second = new RedisReadRateLimiter(secondRedis, properties, metrics, mock(ObservabilityEventWriter.class));
    }

    @AfterEach void closeMetrics() { metrics.close(); }
    @AfterAll static void disconnect() { firstFactory.destroy(); secondFactory.destroy(); }

    @Test
    void exactlyFiveConcurrentRequestsAreAdmittedAcrossIndependentClients() throws Exception {
        var start = new CountDownLatch(1);
        var tasks = new ArrayList<Callable<Long>>();
        for (int i = 0; i < 100; i++) {
            var client = i % 2 == 0 ? first : second;
            tasks.add(() -> { start.await(); return client.acquire("user", "POST", "rooms", 5, 30); });
        }
        try (var executor = Executors.newFixedThreadPool(20)) {
            var futures = tasks.stream().map(executor::submit).toList();
            start.countDown();
            long admitted = 0;
            for (var future : futures) if (future.get(15, TimeUnit.SECONDS) == 0) admitted++;
            assertEquals(5, admitted);
        }
        assertEquals(5L, firstRedis.opsForZSet().zCard(key("user", "POST", "rooms")));
    }

    @Test
    void staggeredRequestsExpireIndividuallyInsteadOfResettingTheWholeWindow() throws Exception {
        for (int i = 0; i < 3; i++) assertEquals(0, first.acquire("user", "POST", "rooms", 5, 2));
        Thread.sleep(1100);
        for (int i = 0; i < 2; i++) assertEquals(0, second.acquire("user", "POST", "rooms", 5, 2));
        long wait = first.acquire("user", "POST", "rooms", 5, 2);
        assertTrue(wait > 0 && wait <= 1000, "remaining wait=" + wait);
        Thread.sleep(wait + 75);
        for (int i = 0; i < 3; i++) assertEquals(0, first.acquire("user", "POST", "rooms", 5, 2));
        assertTrue(second.acquire("user", "POST", "rooms", 5, 2) > 0);
    }

    @Test
    void userMethodAndApiAreIndependent() {
        for (int i = 0; i < 5; i++) assertEquals(0, first.acquire("user", "POST", "rooms", 5, 2));
        assertTrue(second.acquire("user", "POST", "rooms", 5, 2) > 0);
        assertEquals(0, second.acquire("other-user", "POST", "rooms", 5, 2));
        assertEquals(0, second.acquire("user", "GET", "rooms", 5, 2));
        assertEquals(0, second.acquire("user", "POST", "students", 5, 2));
    }

    @Test
    void rejectedRequestsDoNotExtendTtlAndIdleKeysDisappear() throws Exception {
        for (int i = 0; i < 5; i++) assertEquals(0, first.acquire("user", "POST", "rooms", 5, 2));
        String key = key("user", "POST", "rooms");
        long before = firstRedis.getExpire(key, TimeUnit.MILLISECONDS);
        assertTrue(before > 0 && before <= 2001);
        Thread.sleep(50);
        assertTrue(second.acquire("user", "POST", "rooms", 5, 2) > 0);
        long after = firstRedis.getExpire(key, TimeUnit.MILLISECONDS);
        assertTrue(after < before);
        assertEquals(5L, firstRedis.opsForZSet().zCard(key));
        Thread.sleep(after + 75);
        assertFalse(firstRedis.hasKey(key));
        assertEquals(0, first.acquire("user", "POST", "rooms", 5, 2));
    }

    private String key(String user, String method, String api) {
        return properties.getKeyPrefix() + user + ":" + method + ":" + api;
    }
}
