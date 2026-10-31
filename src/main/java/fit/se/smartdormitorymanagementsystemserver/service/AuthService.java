package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.AuthClient;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLoginRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLogoutRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthRefreshRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthUserResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.ChangePasswordRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RefreshToken;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RefreshTokenRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionService permissionService;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PermissionService permissionService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
    }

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
        return issueTokens(user, AuthClient.fromWire(request.client()));
    }

    @Transactional
    public AuthResponse refresh(AuthRefreshRequest request) {
        RefreshToken refreshToken = refreshTokenRepository
                .findByTokenHashAndRevokedFalseAndExpiresAtAfter(
                        hashToken(request.refreshToken()), OffsetDateTime.now(ZoneOffset.UTC))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        if (!refreshToken.getUser().isActive() || refreshToken.getUser().getDeletedAt() != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản đã bị vô hiệu hóa");
        }

        refreshToken.setRevoked(true);
        refreshTokenRepository.save(refreshToken);

        // Token mới giữ nguyên ứng dụng (web / mobile) để gia hạn đúng thời hạn của ứng dụng đó.
        return issueTokens(refreshToken.getUser(), refreshToken.getClient());
    }

    @Transactional
    public void logout(AuthLogoutRequest request) {
        String tokenHash = hashToken(request.refreshToken());
        RefreshToken refreshToken = refreshTokenRepository
                .findByTokenHashAndRevokedFalseAndExpiresAtAfter(tokenHash, OffsetDateTime.now(ZoneOffset.UTC))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        refreshToken.setRevoked(true);
        refreshTokenRepository.save(refreshToken);
    }

    @Transactional(readOnly = true)
    public AuthUserResponse getSession(String username) {
        User user = userRepository
                .findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        return AuthUserResponse.from(user, permissionService.getEffectivePermissions(user));
    }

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

    private AuthResponse issueTokens(User user, AuthClient client) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshTokenValue = generateRefreshTokenValue();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(hashToken(refreshTokenValue));
        refreshToken.setExpiresAt(jwtService.getRefreshTokenExpiresAt(client));
        refreshToken.setClient(client);
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return new AuthResponse(
                accessToken,
                refreshTokenValue,
                "Bearer",
                jwtService.getAccessTokenExpiresInSeconds(),
                jwtService.getRefreshTokenExpiresInSeconds(client),
                AuthUserResponse.from(user, permissionService.getEffectivePermissions(user)));
    }

    private String generateRefreshTokenValue() {
        return UUID.randomUUID() + "." + UUID.randomUUID();
    }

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
