package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.AiRateLimitException;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiAgentStep;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolExecutor;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Client gọi AI service cho chat: hỏi đáp RAG, bước agent và đánh giá câu trả lời. */
@Service
public class AiChatClient {
    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String serviceToken;

    /** Tạo client chat AI với địa chỉ AI service và service token. */
    public AiChatClient(
            ObjectMapper objectMapper,
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.service-token:}") String serviceToken) {
        this.objectMapper = objectMapper;
        this.baseUrl = AiServiceApiUrlNormalizer.normalizeApiBaseUrl(baseUrl);
        this.serviceToken = serviceToken;
    }

    /** Hỏi AI theo tài liệu nội quy (RAG) với giọng điệu, ngôn ngữ và phạm vi cho trước. */
    public ChatAiMessageResponse askQuestion(
            String question,
            String conversationId,
            String userId,
            String responseTone,
            String responseLanguage,
            boolean allowOutOfScope,
            boolean useRegulations) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("question", question);
        payload.put("user_id", userId);
        payload.put("response_tone", responseTone);
        payload.put("response_language", responseLanguage);
        payload.put("allow_out_of_scope", allowOutOfScope);
        payload.put("use_regulations", useRegulations);
        if (conversationId != null && !conversationId.isBlank()) {
            payload.put("conversation_id", conversationId);
        }

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat"))
                .timeout(Duration.ofMinutes(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));
        addServiceToken(request);

        try {
            HttpResponse<String> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw aiServiceFailure(response);
            }
            return mapChatResponse(objectMapper.readTree(response.body()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Yêu cầu Chat AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ Chat AI");
        }
    }

    /** Gửi đánh giá của người dùng cho một lượt hỏi đáp. */
    public void submitFeedback(String interactionId, int rating, String comment) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("rating", rating);
        if (comment != null && !comment.isBlank()) payload.put("comment", comment.trim());

        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/interactions/" + interactionId + "/feedback"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));
        addServiceToken(request);

        try {
            HttpResponse<String> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw aiServiceFailure(response);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Yêu cầu đánh giá Chat AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ Chat AI");
        }
    }

    /**
     * Bắt đầu lượt hỏi có thể cần dữ liệu hệ thống. {@code tools} là khai báo công cụ đã lọc theo
     * quyền của người hỏi; AI service chỉ đề nghị gọi, Spring Boot tự thực thi.
     */
    public ChatAiAgentStep startAgent(
            String question,
            String conversationId,
            String userId,
            String actorRole,
            List<Map<String, Object>> tools,
            String refusalMessage,
            String responseTone,
            String responseLanguage,
            boolean allowOutOfScope,
            boolean useRegulations) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("question", question);
        payload.put("user_id", userId);
        payload.put("actor_role", actorRole);
        payload.set("tools", objectMapper.valueToTree(tools));
        payload.put("refusal_message", refusalMessage);
        payload.put("response_tone", responseTone);
        payload.put("response_language", responseLanguage);
        payload.put("allow_out_of_scope", allowOutOfScope);
        payload.put("use_regulations", useRegulations);
        if (conversationId != null && !conversationId.isBlank()) {
            payload.put("conversation_id", conversationId);
        }
        return mapAgentStep(post("/chat/agent", payload));
    }

    /** Gửi kết quả công cụ (chỉ phần dữ liệu tối giản, không gồm khối hiển thị) để AI viết tiếp câu trả lời. */
    public ChatAiAgentStep continueAgent(
            String turnId, String userId, List<ChatAiToolExecutor.Execution> executions) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("turn_id", turnId);
        payload.put("user_id", userId);
        ArrayNode results = payload.putArray("tool_results");
        for (ChatAiToolExecutor.Execution execution : executions) {
            ObjectNode result = results.addObject();
            result.put("id", execution.id());
            result.put("name", execution.name());
            result.put("ok", execution.ok());
            if (execution.ok()) result.set("data", execution.data());
            else result.put("error", execution.error());
        }
        return mapAgentStep(post("/chat/agent/continue", payload));
    }

    /** Gọi API AI (timeout 2 phút); lỗi chuyển thành thông điệp dễ hiểu. */
    private JsonNode post(String path, ObjectNode payload) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofMinutes(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()));
        addServiceToken(request);
        try {
            HttpResponse<String> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw aiServiceFailure(response);
            }
            return objectMapper.readTree(response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Yêu cầu Chat AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ Chat AI");
        }
    }

    /** Bước agent từ phản hồi AI: trả lời hay yêu cầu gọi công cụ. */
    @SuppressWarnings("unchecked")
    private ChatAiAgentStep mapAgentStep(JsonNode json) {
        List<ChatAiToolExecutor.Call> calls = json.path("tool_calls").valueStream()
                .map(call -> new ChatAiToolExecutor.Call(
                        call.path("id").asText(),
                        call.path("name").asText(),
                        call.path("arguments").isObject()
                                ? (Map<String, Object>) objectMapper.convertValue(call.path("arguments"), Map.class)
                                : Map.<String, Object>of()))
                .toList();
        return new ChatAiAgentStep(
                json.path("status").asText(),
                json.path("conversation_id").asText(),
                json.path("intent").asText(),
                textOrNull(json.path("turn_id")),
                calls,
                textOrNull(json.path("answer")),
                textOrNull(json.path("interaction_id")),
                mapCitations(json.path("citations")),
                json.path("grounded").asBoolean(),
                json.path("out_of_scope_answer").asBoolean(),
                json.path("data_answer").asBoolean());
    }

    /** Chuỗi của nút JSON; thiếu hoặc null thì null. */
    private static String textOrNull(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : node.asText();
    }

    /** Câu trả lời chat từ phản hồi AI. */
    private ChatAiMessageResponse mapChatResponse(JsonNode json) {
        return new ChatAiMessageResponse(
                json.path("interaction_id").asText(),
                json.path("conversation_id").asText(),
                json.path("answer").asText(),
                mapCitations(json.path("citations")),
                json.path("grounded").asBoolean(),
                json.path("out_of_scope_answer").asBoolean());
    }

    /** Trích dẫn nguồn từ phản hồi AI. */
    private static List<ChatAiMessageResponse.CitationResponse> mapCitations(JsonNode citations) {
        return citations.valueStream()
                .map(citation -> new ChatAiMessageResponse.CitationResponse(
                        citation.path("source_id").asText(),
                        citation.path("document_id").asText(),
                        citation.path("document_version").asInt(),
                        citation.path("filename").asText(),
                        citation.path("excerpt").asText(),
                        citation.path("score").asDouble(),
                        citation.path("page_number").isNull()
                                ? null
                                : citation.path("page_number").asInt(),
                        citation.path("section").isNull()
                                ? null
                                : citation.path("section").asText()))
                .toList();
    }

    /** Thêm service token nếu có cấu hình. */
    private void addServiceToken(HttpRequest.Builder request) {
        if (!serviceToken.isBlank()) request.header("X-Service-Token", serviceToken);
    }

    /** Giữ mã 429 và thời gian thử lại khi AI service vượt hạn mức nhà cung cấp. */
    private ApiException aiServiceFailure(HttpResponse<String> response) {
        String message = extractAiServiceErrorMessage(response.body());
        if (response.statusCode() != 429) {
            return new ApiException(HttpStatus.BAD_GATEWAY, message);
        }
        String code = "AI_RATE_LIMITED";
        Long retryAfter = parseRetryAfter(response.headers().firstValue("Retry-After").orElse(null));
        try {
            JsonNode json = objectMapper.readTree(response.body());
            if ("ai_quota_exhausted".equals(json.path("code").asText())) {
                code = "AI_QUOTA_EXHAUSTED";
            }
            if (retryAfter == null) {
                retryAfter = parseRetryAfter(json.path("retry_after_seconds").asText());
            }
        } catch (RuntimeException ignored) {
            // Even a non-JSON quota response must retain HTTP 429.
        }
        return new AiRateLimitException(message, code, retryAfter);
    }

    private static Long parseRetryAfter(String value) {
        if (value == null || !value.matches("[0-9]+")) return null;
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** Thông điệp lỗi trong phản hồi AI (gồm lỗi kiểm tra dữ liệu). */
    private String extractAiServiceErrorMessage(String responseBody) {
        try {
            JsonNode json = objectMapper.readTree(responseBody);
            String message = json.path("message").asText();
            if (!message.isBlank()) return message;

            JsonNode detail = json.path("detail");
            if (detail.isTextual() && !detail.asText().isBlank()) return detail.asText();
            if (detail.isArray()) {
                String validationMessage = detail.valueStream()
                        .map(this::formatAiValidationError)
                        .filter(item -> !item.isBlank())
                        .collect(Collectors.joining("; "));
                if (!validationMessage.isBlank()) return validationMessage;
            }
        } catch (Exception ignored) {
        }
        return "Dịch vụ Chat AI chưa thể xử lý yêu cầu";
    }

    /** Mô tả một lỗi kiểm tra dữ liệu của AI service. */
    private String formatAiValidationError(JsonNode validationError) {
        String fieldPath = validationError.path("loc").valueStream()
                .map(JsonNode::asText)
                .filter(item -> !item.isBlank() && !item.equals("body"))
                .collect(Collectors.joining("."));
        String errorMessage = validationError.path("msg").asText();
        if (errorMessage.isBlank()) return "";
        return fieldPath.isBlank() ? errorMessage : fieldPath + ": " + errorMessage;
    }
}
