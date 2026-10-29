package fit.se.ratelimittest;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import fit.se.smartdormitorymanagementsystemserver.config.ReadRateLimitWebConfig;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.exception.GlobalExceptionHandler;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.*;
import fit.se.smartdormitorymanagementsystemserver.service.PermissionService;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityEventWriter;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityService;
import fit.se.smartdormitorymanagementsystemserver.controller.ObservabilityController;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Real SecurityFilterChain + MVC interceptor, without booting repositories, schedulers or external DBs. */
class ReadRateLimitWebTests {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private RedisReadRateLimiter limiter;
    private ListController controller;
    private User user;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, "app.cors.allowed-origins=http://frontend.test");
        context.register(WebConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        limiter = context.getBean(RedisReadRateLimiter.class);
        controller = context.getBean(ListController.class);
        user = new User();
        user.setId("database-id");
        user.setUsername("existing-username");
        user.setRole(UserRole.ADMIN);
        user.setActive(true);
        when(context.getBean(JwtService.class).isAccessTokenValid("valid")).thenReturn(true);
        when(context.getBean(JwtService.class).extractUsername("valid")).thenReturn(user.getUsername());
        when(context.getBean(UserRepository.class).findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        when(context.getBean(PermissionService.class).getEffectivePermissions(user)).thenReturn(Set.of());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void sixthRequestReturns429WithRetryAfterAndCorsWhileAliasesShareTheSameKey() throws Exception {
        when(limiter.acquire("database-id", "POST", "test.search", 5, 2))
                .thenReturn(0L, 0L, 0L, 0L, 0L, 1499L);
        for (int i = 0; i < 5; i++) {
            mvc.perform(post(i % 2 == 0 ? "/management/test/search" : "/management/test/searchRequest")
                            .header("Authorization", "Bearer valid"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("existing-username"));
        }
        mvc.perform(post("/management/test/search").header("Authorization", "Bearer valid")
                        .header("Origin", "http://frontend.test"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "2"))
                .andExpect(header().string("Access-Control-Expose-Headers", "Authorization, Retry-After, X-Request-ID"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.path").value("/management/test/search"));
        assertEquals(5, controller.calls.get());
        verify(limiter, times(6)).acquire("database-id", "POST", "test.search", 5, 2);
    }

    @Test
    void invalidTokenAndForbiddenRoleAreRejectedBeforeCallingRedis() throws Exception {
        mvc.perform(post("/management/test/search")).andExpect(status().isUnauthorized());
        mvc.perform(post("/management/test/search").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        user.setRole(UserRole.STUDENT);
        mvc.perform(post("/management/test/search").header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(limiter);
        assertEquals(0, controller.calls.get());
    }

    @Test
    void writesAndUnannotatedDetailsDoNotUseRedis() throws Exception {
        for (int i = 0; i < 7; i++) {
            mvc.perform(post("/management/test/write").header("Authorization", "Bearer valid"))
                    .andExpect(status().isOk());
            mvc.perform(post("/management/test/detail").header("Authorization", "Bearer valid"))
                    .andExpect(status().isOk());
        }
        verifyNoInteractions(limiter);
        assertEquals(7, controller.writes.get());
    }

    @Test
    void blockedIotAndAiProxyRequestsNeverReachTheirUpstreamCalls() throws Exception {
        when(limiter.acquire(anyString(), anyString(), anyString(), anyInt(), anyInt())).thenReturn(1000L);
        mvc.perform(post("/management/test/iot-list").header("Authorization", "Bearer valid"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/management/test/ai-list").header("Authorization", "Bearer valid"))
                .andExpect(status().isTooManyRequests());
        assertEquals(0, controller.upstreamCalls.get());
    }

    @Test
    void redisFailureReturns503AndDoesNotCallController() throws Exception {
        when(limiter.acquire(anyString(), anyString(), anyString(), anyInt(), anyInt()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Redis unavailable",
                        "READ_RATE_LIMIT_UNAVAILABLE", null));
        mvc.perform(post("/management/test/search").header("Authorization", "Bearer valid"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("READ_RATE_LIMIT_UNAVAILABLE"))
                .andExpect(header().doesNotExist("Retry-After"));
        assertEquals(0, controller.calls.get());
    }

    @Test
    void disabledFeatureDoesNotCallRedis() throws Exception {
        context.getBean(ReadRateLimitProperties.class).setEnabled(false);
        for (int i = 0; i < 7; i++) {
            mvc.perform(post("/management/test/search").header("Authorization", "Bearer valid"))
                    .andExpect(status().isOk());
        }
        verifyNoInteractions(limiter);
    }

    @Test
    void operationalHistoryIsAdminOnlyEvenWhenEmployeesHaveAuditPermissions() throws Exception {
        user.setRole(UserRole.EMPLOYEE);
        when(context.getBean(PermissionService.class).getEffectivePermissions(user))
                .thenReturn(Set.of("nhat_ky_he_thong.xem"));
        mvc.perform(post("/management/observability/redis-logs/search").header("Authorization", "Bearer valid")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        user.setRole(UserRole.STUDENT);
        mvc.perform(post("/management/observability/status").header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(context.getBean(ObservabilityService.class));
        verifyNoInteractions(limiter);
    }

    @Test
    void adminCanReadHistoryWithoutCallingTheRedisLimiter() throws Exception {
        when(context.getBean(ObservabilityService.class).redisLogs(any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));
        mvc.perform(post("/management/observability/redis-logs/search").header("Authorization", "Bearer valid")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.size").value(20));
        verifyNoInteractions(limiter);
    }

    @Test
    void invalidLogPaginationOrDatesReturn400WithoutReadingStorage() throws Exception {
        mvc.perform(post("/management/observability/rate-limit-events/search").header("Authorization", "Bearer valid")
                        .contentType("application/json").content("{\"size\":501}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/management/observability/rate-limit-events/search").header("Authorization", "Bearer valid")
                        .contentType("application/json").content("{\"from\":\"invalid-date\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(context.getBean(ObservabilityService.class));
    }

    @Test
    void redispatchAndRepeatedInterceptorInvocationDoNotConsumeAdditionalRequests() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUserPrincipal("database-id", "existing-username"), null, List.of()));
        var handler = new HandlerMethod(controller, ListController.class.getMethod("search"));
        var request = new MockHttpServletRequest("POST", "/management/test/search");
        var response = new MockHttpServletResponse();
        var interceptor = context.getBean(ReadRateLimitInterceptor.class);
        assertTrue(interceptor.preHandle(request, response, handler));
        assertTrue(interceptor.preHandle(request, response, handler));
        request.setDispatcherType(DispatcherType.ASYNC);
        assertTrue(interceptor.preHandle(request, response, handler));
        request.setDispatcherType(DispatcherType.ERROR);
        assertTrue(interceptor.preHandle(request, response, handler));
        verify(limiter, times(1)).acquire("database-id", "POST", "test.search", 5, 2);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, JwtAuthenticationFilter.class, ReadRateLimitWebConfig.class,
            ReadRateLimitInterceptor.class, GlobalExceptionHandler.class, ListController.class, ObservabilityController.class})
    static class WebConfiguration {
        @Bean RedisReadRateLimiter limiter() { return mock(RedisReadRateLimiter.class); }
        @Bean ObservabilityEventWriter eventWriter() { return mock(ObservabilityEventWriter.class); }
        @Bean ObservabilityService observability() { return mock(ObservabilityService.class); }
        @Bean ReadRateLimitProperties properties() { return new ReadRateLimitProperties(); }
        @Bean JwtService jwt() { return mock(JwtService.class); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean PermissionService permissions() { return mock(PermissionService.class); }
    }

    @RestController
    public static class ListController {
        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger writes = new AtomicInteger();
        final AtomicInteger upstreamCalls = new AtomicInteger();

        @ReadRateLimit(key = "test.search")
        @PostMapping({"/management/test/search", "/management/test/searchRequest"})
        public List<String> search() {
            calls.incrementAndGet();
            return List.of(SecurityContextHolder.getContext().getAuthentication().getName());
        }
        @ReadRateLimit(key = "test.iot")
        @PostMapping("/management/test/iot-list")
        public List<String> iot() { upstreamCalls.incrementAndGet(); return List.of(); }
        @ReadRateLimit(key = "test.ai")
        @PostMapping("/management/test/ai-list")
        public List<String> ai() { upstreamCalls.incrementAndGet(); return List.of(); }
        @PostMapping("/management/test/write")
        public String write() { writes.incrementAndGet(); return "saved"; }
        @PostMapping("/management/test/detail")
        public String detail() { return "detail"; }
    }
}
