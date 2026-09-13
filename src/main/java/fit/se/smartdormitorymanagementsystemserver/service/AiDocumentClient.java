package fit.se.smartdormitorymanagementsystemserver.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AiDocumentClient {
    public record IndexedDocument(String id, int version, int chunkCount) {}

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String serviceToken;

    public AiDocumentClient(
            ObjectMapper objectMapper,
            @Value("${app.ai.base-url}") String baseUrl,
            @Value("${app.ai.service-token:}") String serviceToken) {
        this.objectMapper = objectMapper;
        this.baseUrl = AiServiceApiUrlNormalizer.normalizeApiBaseUrl(baseUrl);
        this.serviceToken = serviceToken;
    }

    public IndexedDocument index(
            byte[] content, String filename, String contentType, String documentId, String userId) {
        String boundary = "----sdms-" + UUID.randomUUID();
        byte[] body = multipart(boundary, content, filename, contentType, documentId);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + "/documents"))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("X-User-ID", userId == null ? "system" : userId)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        addServiceToken(builder);
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, aiError(response.body()));
            }
            JsonNode json = objectMapper.readTree(response.body());
            return new IndexedDocument(
                    json.path("id").asText(documentId),
                    json.path("version").asInt(1),
                    json.path("chunk_count").asInt(0));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Quá trình lập chỉ mục AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ AI");
        }
    }

    public void deleteQuietly(String documentId) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + "/documents/" + documentId))
                .timeout(Duration.ofSeconds(30))
                .DELETE();
        addServiceToken(builder);
        try {
            client.send(builder.build(), HttpResponse.BodyHandlers.discarding());
        } catch (IOException ignored) {
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    public void setActive(String documentId, boolean enabled) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/documents/" + documentId + "/availability"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"enabled\":" + enabled + "}"));
        addServiceToken(builder);
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, aiError(response.body()));
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Quá trình đồng bộ trạng thái AI bị gián đoạn");
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không kết nối được dịch vụ AI");
        }
    }

    private void addServiceToken(HttpRequest.Builder builder) {
        if (!serviceToken.isBlank()) builder.header("X-Service-Token", serviceToken);
    }

    private byte[] multipart(
            String boundary, byte[] content, String filename, String contentType, String documentId) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            write(output, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"document_id\"\r\n\r\n"
                    + documentId + "\r\n");
            write(output, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                    + filename.replace("\"", "") + "\"\r\nContent-Type: " + contentType + "\r\n\r\n");
            output.write(content);
            write(output, "\r\n--" + boundary + "--\r\n");
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void write(ByteArrayOutputStream output, String value) throws IOException {
        output.write(value.getBytes(StandardCharsets.UTF_8));
    }

    private String aiError(String body) {
        try {
            JsonNode json = objectMapper.readTree(body);
            String message = json.path("message").asText();
            if (message.isBlank()) message = json.path("detail").asText();
            if (!message.isBlank()) return "AI không thể lập chỉ mục: " + message;
        } catch (Exception ignored) {
        }
        return "AI không thể lập chỉ mục tài liệu";
    }
}
