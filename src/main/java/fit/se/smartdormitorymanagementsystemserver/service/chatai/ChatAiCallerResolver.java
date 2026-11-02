package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Người đang hỏi theo phiên đăng nhập hiện tại: user từ JWT, quyền đã được
 * {@code JwtAuthenticationFilter} nạp lại từ DB cho request này.
 */
@Component
public class ChatAiCallerResolver {
    private final CurrentUserService currentUserService;

    /** Tạo bộ xác định người hỏi từ người dùng hiện tại. */
    public ChatAiCallerResolver(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    /** Người đang đăng nhập kèm các quyền hiệu lực trong SecurityContext. */
    public ChatAiCaller current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Set<String> authorities = authentication == null
                ? Set.of()
                : authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(authority -> !authority.startsWith("ROLE_"))
                        .collect(Collectors.toSet());
        return ChatAiCaller.of(currentUserService.requireCurrentUser(), authorities);
    }
}
