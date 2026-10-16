package fit.se.smartdormitorymanagementsystemserver.config;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import fit.se.smartdormitorymanagementsystemserver.service.BedAvailabilityService;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.Authentication;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final String[] allowedOrigins;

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

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue", "/topic");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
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

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof Authentication authentication)
                || !authentication.isAuthenticated()) {
            throw new IllegalArgumentException("Chưa xác thực WebSocket");
        }
        String destination = accessor.getDestination();
        // Kênh riêng của từng người: mọi tài khoản đăng nhập (sinh viên chỉ nhận cảnh báo, số liệu phòng mình).
        if ("/user/queue/notifies".equals(destination)
                || "/user/queue/registration-payments".equals(destination)
                || "/user/queue/bill-payments".equals(destination)
                || "/user/queue/iot/incidents".equals(destination)
                || "/user/queue/iot/telemetry".equals(destination)) {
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

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Thiếu access token cho kết nối WebSocket");
        }
        String token = header.substring(7);
        if (!jwtService.isAccessTokenValid(token)) {
            throw new IllegalArgumentException("Access token WebSocket không hợp lệ");
        }
        User user = userRepository.findByUsername(jwtService.extractUsername(token))
                .filter(User::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không còn hiệu lực"));
        var authentication = new UsernamePasswordAuthenticationToken(
                user.getUsername(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
        accessor.setUser(authentication);
    }
}
