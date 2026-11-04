package fit.se.smartdormitorymanagementsystemserver.service;

import com.sun.net.httpserver.HttpServer;
import fit.se.smartdormitorymanagementsystemserver.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Local HTTP stub only; no Spring context, database or real Gemini calls. */
class AiChatClientRateLimitTest {
    HttpServer upstream;
    AiChatClient client;
    int responseStatus = 429;
    String body = "{\"code\":\"ai_quota_exhausted\",\"message\":\"Daily quota exhausted\",\"retry_after_seconds\":71233}";
    String retryHeader = "71233";

    @BeforeEach void start() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/api/sdms/v1", exchange -> {
            exchange.getRequestBody().readAllBytes();
            if (retryHeader != null) exchange.getResponseHeaders().set("Retry-After", retryHeader);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        upstream.start();
        client = new AiChatClient(new ObjectMapper(), "http://127.0.0.1:" + upstream.getAddress().getPort(), "test-token");
    }

    @AfterEach void stop() { if (upstream != null) upstream.stop(0); }

    @Test void ragPreservesDailyQuotaAndRetryAfter() {
        var error = assertThrows(AiRateLimitException.class, () -> client.askQuestion("question",null,"user","friendly","vi",false,true));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,error.getStatus());
        assertEquals("AI_QUOTA_EXHAUSTED",error.getCode());
        assertEquals(71233L,error.getRetryAfterSeconds());
    }

    @Test void agentStartAndContinueAlsoPreserveQuota() {
        assertThrows(AiRateLimitException.class, () -> client.startAgent("question",null,"user","STUDENT",List.of(),"refusal","friendly","vi",false,true));
        assertThrows(AiRateLimitException.class, () -> client.continueAgent("turn","user",List.of()));
    }

    @Test void retryDelayCanComeFromJsonWhenHeaderIsMissing() {
        retryHeader = null;
        var error = assertThrows(AiRateLimitException.class, () -> client.askQuestion("question",null,"user","friendly","vi",false,true));
        assertEquals(71233L,error.getRetryAfterSeconds());
    }

    @Test void malformedRateLimitBodyStillReturns429() {
        body = "not json"; retryHeader = "invalid";
        var error = assertThrows(AiRateLimitException.class, () -> client.askQuestion("question",null,"user","friendly","vi",false,true));
        assertEquals("AI_RATE_LIMITED",error.getCode());
        assertNull(error.getRetryAfterSeconds());
    }

    @Test void nonQuotaUpstreamFailureStillReturnsBadGateway() {
        responseStatus = 503;
        var error = assertThrows(ApiException.class, () -> client.askQuestion("question",null,"user","friendly","vi",false,true));
        assertEquals(HttpStatus.BAD_GATEWAY,error.getStatus());
    }

    @Test void controllerAdvicePreservesRateLimitCodeAndHeader() {
        var request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/sdms/v1/chat-ai/messages");
        var response = new GlobalExceptionHandler().handleAiRateLimit(new AiRateLimitException("Quota", "AI_QUOTA_EXHAUSTED", 71233L),request);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,response.getStatusCode());
        assertEquals("71233",response.getHeaders().getFirst("Retry-After"));
        assertEquals("AI_QUOTA_EXHAUSTED",response.getBody().code());
    }
}
