package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLoginRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLogoutRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthRefreshRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthUserResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.ChangePasswordRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.AuthClient;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RefreshToken;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RefreshTokenRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import fit.se.smartdormitorymanagementsystemserver.security.MobileSessionGuard;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Xác thực: đăng nhập, làm mới token, đăng xuất, phiên hiện tại và đổi mật khẩu. */
@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionService permissionService;
    private final MobileSessionNotifier mobileSessionNotifier;

    /** Tạo dịch vụ xác thực. */
    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PermissionService permissionService,
            MobileSessionNotifier mobileSessionNotifier) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
        this.mobileSessionNotifier = mobileSessionNotifier;
    }

    /**
     * Đăng nhập: kiểm tra tài khoản còn hoạt động và mật khẩu, cấp access/refresh token, ghi lần đăng nhập. Đăng nhập
     * mobile mở phiên mới thay phiên mobile cũ: máy đăng nhập trước bị đẩy ra (SESSION_REPLACED).
     */
    @Transactional
    public AuthResponse login(AuthLoginRequest request) {
        User user = userRepository
                .findByUsername(request.username().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại"));

        if (!user.isActive() || user.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản đã bị vô hiệu hóa");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sai mật khẩu");
        }

        user.setLastLoginAt(OffsetDateTime.now(ZoneOffset.UTC));
        AuthClient client = AuthClient.fromWire(request.client());
        String sessionId = null;
        if (client == AuthClient.MOBILE) {
            sessionId = UUID.randomUUID().toString();
            user.setMobileSessionId(sessionId);
            userRepository.save(user);
            mobileSessionNotifier.sessionChanged(user.getUsername());
        }
        return issueTokens(user, client, null, sessionId);
    }

    /**
     * Đổi refresh token lấy cặp token mới. Token đã đổi trước đó vẫn được nhận lại chừng nào máy chưa dùng tới
     * token con (vd. phản hồi lần làm mới trước bị mất, hoặc hai lượt làm mới cùng lúc); khi token con đã được
     * dùng hoặc phiên bị thu hồi thì từ chối.
     */
    @Transactional
    public AuthResponse refresh(AuthRefreshRequest request) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Optional<RefreshToken> stored =
                refreshTokenRepository.findByTokenHashAndExpiresAtAfter(hashToken(request.refreshToken()), now);
        // Máy đã bị đăng nhập đè: báo rõ để app hiện thông báo thay vì đăng xuất im lặng.
        if (stored.filter(token -> MobileSessionGuard.isReplaced(
                        token.getUser(), token.getClient() == AuthClient.MOBILE, token.getSessionId()))
                .isPresent()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, MobileSessionGuard.MESSAGE, MobileSessionGuard.CODE, null);
        }
        RefreshToken refreshToken = stored
                .filter(token -> !token.isRevoked())
                .filter(token -> token.getRotatedAt() == null || !refreshTokenRepository.existsConsumedChild(token.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        if (!refreshToken.getUser().isActive() || refreshToken.getUser().getDeletedAt() != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản đã bị vô hiệu hóa");
        }

        if (refreshToken.getRotatedAt() == null) {
            refreshToken.setRotatedAt(now);
            refreshTokenRepository.save(refreshToken);
        }

        // Token mới giữ nguyên ứng dụng (web / mobile) để gia hạn đúng thời hạn của ứng dụng đó.
        return issueTokens(
                refreshToken.getUser(), refreshToken.getClient(), refreshToken.getId(), refreshToken.getSessionId());
    }

    /** Thu hồi refresh token. */
    @Transactional
    public void logout(AuthLogoutRequest request) {
        String tokenHash = hashToken(request.refreshToken());
        RefreshToken refreshToken = refreshTokenRepository
                .findByTokenHashAndRevokedFalseAndExpiresAtAfter(tokenHash, OffsetDateTime.now(ZoneOffset.UTC))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        refreshToken.setRevoked(true);
        refreshTokenRepository.save(refreshToken);
    }

    /** Thông tin tài khoản đang đăng nhập kèm quyền hiệu lực. */
    @Transactional(readOnly = true)
    public AuthUserResponse getSession(String username) {
        User user = userRepository
                .findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        return AuthUserResponse.from(user, permissionService.getEffectivePermissions(user));
    }

    /** Đổi mật khẩu khi mật khẩu cũ đúng; thu hồi mọi phiên đăng nhập khác. */
    @Transactional
    public void changePassword(String username, ChangePasswordRequest request) {
        User user = userRepository
                .findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Xác nhận mật khẩu không khớp");
        }
        if (!request.newPassword().matches("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu phải có 8-72 ký tự, gồm chữ và số");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(user.getId());
    }

    /**
     * Cấp access token và lưu refresh token (dạng băm) theo thời hạn của loại client; {@code parentId} là token vừa
     * đổi, {@code sessionId} là phiên mobile (null với web).
     */
    private AuthResponse issueTokens(User user, AuthClient client, String parentId, String sessionId) {
        String accessToken = jwtService.generateAccessToken(user, sessionId);
        String refreshTokenValue = generateRefreshTokenValue();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(hashToken(refreshTokenValue));
        refreshToken.setExpiresAt(jwtService.getRefreshTokenExpiresAt(client));
        refreshToken.setClient(client);
        refreshToken.setRevoked(false);
        refreshToken.setParentId(parentId);
        refreshToken.setSessionId(sessionId);
        refreshTokenRepository.save(refreshToken);

        return new AuthResponse(
                accessToken,
                refreshTokenValue,
                "Bearer",
                jwtService.getAccessTokenExpiresInSeconds(),
                jwtService.getRefreshTokenExpiresInSeconds(client),
                AuthUserResponse.from(user, permissionService.getEffectivePermissions(user)));
    }

    /** Chuỗi refresh token ngẫu nhiên. */
    private String generateRefreshTokenValue() {
        return UUID.randomUUID() + "." + UUID.randomUUID();
    }

    /** Băm SHA-256 refresh token trước khi lưu/so sánh. */
    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashedBytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashedBytes);
        } catch (NoSuchAlgorithmException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống");
        }
    }
}
