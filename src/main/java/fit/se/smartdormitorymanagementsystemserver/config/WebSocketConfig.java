package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import fit.se.smartdormitorymanagementsystemserver.security.MobileSessionGuard;
import fit.se.smartdormitorymanagementsystemserver.service.BedAvailabilityService;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/** Cấu hình WebSocket STOMP cho thông báo realtime, xác thực bằng JWT. */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final String[] allowedOrigins;

    /** Tạo cấu hình dùng dịch vụ JWT, kho người dùng và danh sách origin được phép. */
    public WebSocketConfig(
            JwtService jwtService,
            UserRepository userRepository,
            @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toArray(String[]::new);
    }

    /** Broker trong bộ nhớ cho {@code /queue} (riêng từng người) và {@code /topic} (chung); prefix gửi {@code /app}. */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue", "/topic");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    /** Endpoint kết nối {@code /ws}, chỉ nhận origin được cấu hình. */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(allowedOrigins);
    }

    /** Kiểm tra JWT khi CONNECT và quyền khi SUBSCRIBE cho mọi frame từ client. */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            /** CONNECT: xác thực token; SUBSCRIBE: kiểm tra được phép nghe kênh đó. */
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor =
                        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
                    authenticate(accessor);
                } else if (accessor != null && StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    authorizeSubscription(accessor);
                } else if (accessor != null && StompCommand.SEND.equals(accessor.getCommand())) {
                    throw new IllegalArgumentException("Client không được gửi thông điệp WebSocket");
                }
                return message;
            }
        });
    }

    /**
     * Kênh riêng (/user/queue/...) mà server có gửi tới. Thiếu kênh nào ở đây thì client đăng ký kênh đó sẽ bị
     * từ chối và mất cả kết nối WebSocket, rồi tự nối lại liên tục (mỗi lần nối lại client tải lại dữ liệu).
     */
    private static final Set<String> USER_QUEUES = Set.of(
            "/user/queue/notifies",
            "/user/queue/chat",
            "/user/queue/chat-typing",
            "/user/queue/session",
            "/user/queue/registration-payments",
            "/user/queue/bill-payments",
            "/user/queue/room-utility-payments",
            "/user/queue/room-utility-accounts",
            "/user/queue/iot/incidents",
            "/user/queue/iot/telemetry");

    /** Chỉ người đã xác thực được subscribe, và chỉ vào kênh mà vai trò/quyền của họ được phép. */
    private void authorizeSubscription(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof Authentication authentication)
                || !authentication.isAuthenticated()) {
            throw new IllegalArgumentException("Chưa xác thực WebSocket");
        }
        String destination = accessor.getDestination();
        // Kênh riêng của từng người: mọi tài khoản đăng nhập (sinh viên chỉ nhận cảnh báo, số liệu phòng mình).
        if (USER_QUEUES.contains(destination)) {
            return;
        }
        // Chỗ trống giường khi đăng ký KTX: mọi tài khoản đăng nhập.
        if (BedAvailabilityService.TOPIC.equals(destination)) {
            return;
        }
        // Kênh chung toàn hệ thống: chỉ quản lý.
        if (("/topic/iot/incidents".equals(destination) || "/topic/iot/telemetry".equals(destination))
                && authentication.getAuthorities().stream().anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN")
                        || authority.getAuthority().equals("ROLE_EMPLOYEE"))) {
            return;
        }
        throw new IllegalArgumentException("Không có quyền theo dõi kênh WebSocket này");
    }

    /** Đọc header {@code Authorization: Bearer} của frame CONNECT, xác thực token và gắn người dùng vào phiên. */
    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Thiếu access token cho kết nối WebSocket");
        }
        String token = header.substring(7);
        if (!jwtService.isAccessTokenValid(token)) {
            throw new IllegalArgumentException("Access token WebSocket không hợp lệ");
        }
        String sessionId = jwtService.extractSessionId(token);
        User user = userRepository.findByUsername(jwtService.extractUsername(token))
                .filter(User::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không còn hiệu lực"));
        if (MobileSessionGuard.isReplaced(user, sessionId != null, sessionId)) {
            throw new IllegalArgumentException(MobileSessionGuard.MESSAGE);
        }
        var authentication = new UsernamePasswordAuthenticationToken(
                user.getUsername(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
        accessor.setUser(authentication);
    }
}
