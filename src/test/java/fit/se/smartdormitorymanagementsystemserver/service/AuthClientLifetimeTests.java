package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLoginRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthRefreshRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.AuthClient;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RefreshToken;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RefreshTokenRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Web giữ phiên 8 giờ, mobile 30 ngày; làm mới phiên giữ nguyên loại ứng dụng. */
class AuthClientLifetimeTests {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = new JwtService("base64:" + "c2VjcmV0LXNlY3JldC1zZWNyZXQtc2VjcmV0LXNlY3JldC1zZWNyZXQtMTIzNDU2", 15, 8, 720);
    private final List<RefreshToken> saved = new ArrayList<>();
    private AuthService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtService, mock(PermissionService.class));
        user = new User();
        user.setId("u-1");
        user.setUsername("22000123");
        user.setFullName("Nguyễn Văn An");
        user.setRole(UserRole.STUDENT);
        user.setActive(true);
        when(userRepository.findByUsername("22000123")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), any())).thenReturn(true);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            saved.add(token);
            return token;
        });
    }

    @Test
    void webLoginKeepsShortLifetime() {
        var response = service.login(new AuthLoginRequest("22000123", "secret", null));
        assertEquals(8 * 3600, response.refreshTokenExpiresInSeconds());
        assertEquals(AuthClient.WEB, saved.get(0).getClient());
    }

    @Test
    void mobileLoginAndRefreshKeepLongLifetime() {
        var login = service.login(new AuthLoginRequest("22000123", "secret", "mobile"));
        assertEquals(720 * 3600, login.refreshTokenExpiresInSeconds());

        RefreshToken stored = saved.get(0);
        when(refreshTokenRepository.findByTokenHashAndRevokedFalseAndExpiresAtAfter(anyString(), any()))
                .thenReturn(Optional.of(stored));
        var refreshed = service.refresh(new AuthRefreshRequest(login.refreshToken()));

        assertEquals(720 * 3600, refreshed.refreshTokenExpiresInSeconds());
        assertEquals(AuthClient.MOBILE, saved.get(saved.size() - 1).getClient());
    }
}
