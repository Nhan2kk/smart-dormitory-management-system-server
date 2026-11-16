package fit.se.smartdormitorymanagementsystemserver.service.webpush;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.WebPushPublicKeyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.WebPushSubscribeRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.notification.Notify;
import fit.se.smartdormitorymanagementsystemserver.models.notification.WebPushSubscription;
import fit.se.smartdormitorymanagementsystemserver.repository.WebPushSubscriptionRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Thông báo đẩy trên web (Web Push + VAPID): lưu đăng ký của trình duyệt và gửi bản sao của thông báo
 * trong hộp thư tới máy người nhận. Gửi bất đồng bộ, lỗi chỉ ghi log để không ảnh hưởng luồng tạo thông báo.
 */
@Service
public class WebPushService {
    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);
    /** Chỉ gửi tới dịch vụ đẩy của trình duyệt, không cho người dùng bắt máy chủ gọi địa chỉ tùy ý. */
    private static final List<String> PUSH_SERVICE_HOSTS = List.of(
            "fcm.googleapis.com", "push.apple.com", "push.services.mozilla.com", "notify.windows.com");
    private static final int MAX_BODY_CHARS = 240;
    /** Trang mở khi bấm vào thông báo trên máy. */
    private static final String OPEN_PATH = "/notifications";

    private final WebPushSubscriptionRepository repository;
    private final WebPushProperties properties;
    private final ObjectMapper mapper;
    private final WebPushEncryptor encryptor = new WebPushEncryptor();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final VapidTokenSigner signer;

    public WebPushService(WebPushSubscriptionRepository repository, WebPushProperties properties, ObjectMapper mapper) {
        this.repository = repository;
        this.properties = properties;
        this.mapper = mapper;
        this.signer = createSigner(properties);
    }

    /** Khóa công khai VAPID để trình duyệt đăng ký; {@code enabled=false} khi máy chủ chưa cấu hình. */
    public WebPushPublicKeyResponse publicKey() {
        return signer == null
                ? new WebPushPublicKeyResponse(false, null)
                : new WebPushPublicKeyResponse(true, properties.getPublicKey().trim());
    }

    /** Lưu (hoặc chuyển sang người dùng hiện tại) đăng ký của trình duyệt này. */
    public void subscribe(User user, WebPushSubscribeRequest request, String userAgent) {
        requireEnabled();
        String endpoint = request.endpoint().trim();
        requirePushServiceEndpoint(endpoint);
        requireKeys(request.keys().p256dh(), request.keys().auth());
        Instant now = Instant.now();
        WebPushSubscription subscription = repository.findById(idOf(endpoint)).orElseGet(() -> {
            WebPushSubscription created = new WebPushSubscription();
            created.setId(idOf(endpoint));
            created.setCreatedAt(now);
            return created;
        });
        subscription.setUserId(user.getId());
        subscription.setEndpoint(endpoint);
        subscription.setP256dh(request.keys().p256dh().trim());
        subscription.setAuth(request.keys().auth().trim());
        subscription.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), 300)));
        subscription.setUpdatedAt(now);
        repository.save(subscription);
    }

    /** Bỏ đăng ký của trình duyệt này (khi tắt thông báo đẩy hoặc đăng xuất). */
    public void unsubscribe(User user, String endpoint) {
        if (endpoint == null || endpoint.isBlank()) return;
        repository.deleteByIdAndUserId(idOf(endpoint.trim()), user.getId());
    }

    /** Gửi thông báo đẩy tương ứng với các thông báo vừa tạo, tới mọi máy đã đăng ký của người nhận. */
    public void deliver(Collection<Notify> notifies) {
        if (signer == null || notifies.isEmpty()) return;
        try {
            Map<String, List<Notify>> byRecipient = notifies.stream()
                    .collect(Collectors.groupingBy(Notify::getRecipientId, LinkedHashMap::new, Collectors.toList()));
            Map<String, List<WebPushSubscription>> subscriptions = repository.findByUserIdIn(byRecipient.keySet()).stream()
                    .collect(Collectors.groupingBy(WebPushSubscription::getUserId));
            byRecipient.forEach((userId, items) -> subscriptions.getOrDefault(userId, List.of())
                    .forEach(subscription -> items.forEach(notify -> send(subscription, notify))));
        } catch (RuntimeException exception) {
            log.warn("Cannot deliver web push notifications", exception);
        }
    }

    private void send(WebPushSubscription subscription, Notify notify) {
        try {
            URI endpoint = URI.create(subscription.getEndpoint());
            byte[] body = encryptor.encrypt(payload(notify), VapidKeys.decode(subscription.getP256dh()),
                    VapidKeys.decode(subscription.getAuth()));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", signer.authorization(endpoint))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", String.valueOf(properties.getTtlSeconds()))
                    .header("Urgency", notify.getPriority() == NotificationPriority.IMPORTANT ? "high" : "normal")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> handleResponse(subscription, response))
                    .exceptionally(error -> {
                        log.warn("Web push to {} failed: {}", endpoint.getHost(), error.getMessage());
                        return null;
                    });
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            log.warn("Cannot prepare web push for subscription {}: {}", subscription.getId(), exception.getMessage());
        }
    }

    /** 404/410: trình duyệt đã hủy đăng ký nên xóa; lỗi khác chỉ ghi log. */
    private void handleResponse(WebPushSubscription subscription, HttpResponse<String> response) {
        int status = response.statusCode();
        if (status == 404 || status == 410) {
            repository.deleteById(subscription.getId());
        } else if (status >= 400) {
            log.warn("Web push rejected by {} with {}: {}", URI.create(subscription.getEndpoint()).getHost(), status,
                    response.body() == null ? "" : response.body().substring(0, Math.min(response.body().length(), 200)));
        }
    }

    /** Nội dung JSON service worker đọc để hiện thông báo. */
    private byte[] payload(Notify notify) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", notify.getId());
        data.put("title", notify.getTitle());
        data.put("body", shorten(notify.getContent()));
        data.put("kind", notify.getKind() == null ? null : notify.getKind().name());
        data.put("url", OPEN_PATH);
        data.put("tag", notify.getId());
        return mapper.writeValueAsString(data).getBytes(StandardCharsets.UTF_8);
    }

    private static String shorten(String content) {
        if (content == null) return "";
        String text = content.strip();
        return text.length() <= MAX_BODY_CHARS ? text : text.substring(0, MAX_BODY_CHARS - 1) + "…";
    }

    private void requireEnabled() {
        if (signer == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Máy chủ chưa bật thông báo đẩy");
        }
    }

    /** Endpoint phải là https của dịch vụ đẩy đã biết. */
    static void requirePushServiceEndpoint(String endpoint) {
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Địa chỉ đăng ký thông báo đẩy không hợp lệ");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean known = PUSH_SERVICE_HOSTS.stream().anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !known) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Địa chỉ đăng ký thông báo đẩy không được hỗ trợ");
        }
    }

    private static void requireKeys(String p256dh, String auth) {
        try {
            VapidKeys.publicKey(VapidKeys.decode(p256dh));
            if (VapidKeys.decode(auth).length != 16) throw new IllegalArgumentException("auth");
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Khóa đăng ký thông báo đẩy không hợp lệ");
        }
    }

    static String idOf(String endpoint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Đọc cặp khóa VAPID; thiếu hoặc sai thì tắt tính năng và ghi log một lần. */
    private static VapidTokenSigner createSigner(WebPushProperties properties) {
        if (!properties.isConfigured()) {
            log.info("Web push disabled: app.web-push.public-key / private-key not configured");
            return null;
        }
        try {
            var publicKey = VapidKeys.publicKey(VapidKeys.decode(properties.getPublicKey()));
            var privateKey = VapidKeys.privateKey(VapidKeys.decode(properties.getPrivateKey()));
            if (!java.util.Arrays.equals(VapidKeys.uncompressed(publicKey), VapidKeys.decode(properties.getPublicKey()))) {
                throw new GeneralSecurityException("public key mismatch");
            }
            return new VapidTokenSigner(privateKey, properties.getPublicKey().trim(), properties.getSubject(), Clock.systemUTC());
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            log.error("Web push disabled: invalid VAPID keys ({})", exception.getMessage());
            return null;
        }
    }
}
