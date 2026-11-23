package fit.se.smartdormitorymanagementsystemserver.security;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.service.PermissionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bộ lọc xác thực request bằng access token JWT trong header Authorization. */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PermissionService permissionService;

    /** Tạo bộ lọc dùng dịch vụ JWT, kho người dùng và dịch vụ quyền. */
    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            PermissionService permissionService) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.permissionService = permissionService;
    }

    /** Token hợp lệ và tài khoản còn hoạt động thì gắn người dùng kèm vai trò, quyền vào SecurityContext. */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            if (jwtService.isAccessTokenValid(token)
                    && SecurityContextHolder.getContext().getAuthentication() == null) {
                String username = jwtService.extractUsername(token);
                String sessionId = jwtService.extractSessionId(token);
                userRepository.findByUsername(username)
                        .filter(User::isActive)
                        .filter(user -> user.getDeletedAt() == null)
                        .ifPresent(user -> {
                            if (MobileSessionGuard.isReplaced(user, sessionId != null, sessionId)) {
                                // Máy này đã bị đăng nhập đè: không xác thực, điểm vào 401 trả mã SESSION_REPLACED.
                                request.setAttribute(MobileSessionGuard.REQUEST_ATTRIBUTE, true);
                            } else {
                                setAuthentication(user);
                            }
                        });
            }
        }

        filterChain.doFilter(request, response);
    }

    /** Gắn người dùng vào SecurityContext với authority {@code ROLE_<vai trò>} và các mã quyền. */
    private void setAuthentication(User user) {
        var authorities = new ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
        permissionService.getEffectivePermissions(user).stream()
                .filter(code -> !"*".equals(code))
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                new AuthenticatedUserPrincipal(user.getId(), user.getUsername()),
                null,
                authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
