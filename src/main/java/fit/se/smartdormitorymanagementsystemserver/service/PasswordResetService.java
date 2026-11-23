package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetStartRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetStartResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.PasswordResetRequest;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.PasswordResetRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RefreshTokenRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quên mật khẩu: gửi mã xác nhận qua email và đặt mật khẩu mới. */
@Service
public class PasswordResetService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordResetRequestRepository resetRequestRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetCodeSender codeSender;
    private final long expiryMinutes;
    private final long resendCooldownSeconds;
    private final int maxAttempts;
    private final String pepper;

    /** Tạo dịch vụ đặt lại mật khẩu với thời hạn mã, thời gian chờ gửi lại và số lần thử. */
    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetRequestRepository resetRequestRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetCodeSender codeSender,
            @Value("${app.password-reset.otp-expiry-minutes:10}") long expiryMinutes,
            @Value("${app.password-reset.resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${app.password-reset.max-attempts:5}") int maxAttempts,
            @Value("${app.password-reset.pepper}") String pepper) {
        this.userRepository = userRepository;
        this.resetRequestRepository = resetRequestRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.codeSender = codeSender;
        this.expiryMinutes = expiryMinutes;
        this.resendCooldownSeconds = resendCooldownSeconds;
        this.maxAttempts = maxAttempts;
        this.pepper = pepper;
    }

    /**
     * Gửi mã xác nhận tới email của tài khoản đang hoạt động (luôn trả cùng phản hồi để không lộ email nào tồn tại).
     */
    @Transactional
    public PasswordResetStartResponse start(PasswordResetStartRequest input) {
        String normalized = normalizeEmail(input.email().trim());
        Optional<User> matchedUser = input.username() == null || input.username().isBlank()
                ? userRepository.findFirstByEmailIgnoreCaseAndActiveTrue(normalized)
                : Optional.of(accountOwning(input.username().trim(), normalized));

        // Return the same response shape for an unknown address to avoid exposing registered accounts.
        if (matchedUser.isEmpty()) {
            return new PasswordResetStartResponse(
                    UUID.randomUUID().toString(), maskEmail(normalized), expiryMinutes * 60);
        }

        User user = matchedUser.get();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        resetRequestRepository.findFirstByUser_IdOrderByCreatedAtDesc(user.getId()).ifPresent(latest -> {
            if (latest.getCreatedAt().plusSeconds(resendCooldownSeconds).isAfter(now)) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Vui lòng chờ trước khi yêu cầu mã mới");
            }
        });

        PasswordResetRequest request = new PasswordResetRequest();
        request.setId(UUID.randomUUID().toString());
        request.setUser(user);
        request.setDestinationHash(hash(normalized));
        String otp = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        request.setOtpHash(hash(request.getId() + ":" + otp));
        request.setAttempts(0);
        request.setExpiresAt(now.plusMinutes(expiryMinutes));
        resetRequestRepository.saveAndFlush(request);

        codeSender.send(user, normalized, otp, expiryMinutes);
        return new PasswordResetStartResponse(
                request.getId(), maskEmail(normalized), expiryMinutes * 60);
    }

    /** Kiểm tra mã (giới hạn số lần thử, hạn dùng), đặt mật khẩu mới và thu hồi mọi phiên đăng nhập. */
    @Transactional(noRollbackFor = ApiException.class)
    public void confirm(PasswordResetConfirmRequest input) {
        PasswordResetRequest request = resetRequestRepository
                .findById(input.requestId())
                .orElseThrow(this::invalidCode);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (request.getConsumedAt() != null || !request.getExpiresAt().isAfter(now)) throw invalidCode();
        if (request.getAttempts() >= maxAttempts) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bạn đã nhập sai quá số lần cho phép. Vui lòng yêu cầu mã mới",
                    "RESET_ATTEMPTS_EXCEEDED",
                    null);
        }

        if (!MessageDigest.isEqual(
                request.getOtpHash().getBytes(StandardCharsets.UTF_8),
                hash(request.getId() + ":" + input.otp()).getBytes(StandardCharsets.UTF_8))) {
            request.setAttempts(request.getAttempts() + 1);
            resetRequestRepository.save(request);
            throw invalidCode();
        }
        validateNewPassword(input.newPassword(), input.confirmPassword(), request.getUser());

        User user = request.getUser();
        user.setPasswordHash(passwordEncoder.encode(input.newPassword()));
        userRepository.save(user);
        request.setConsumedAt(now);
        resetRequestRepository.save(request);
        refreshTokenRepository.revokeAllByUserId(user.getId());
    }

    /** Mật khẩu mới phải khớp xác nhận và khác mật khẩu cũ. */
    private void validateNewPassword(String password, String confirmation, User user) {
        if (!password.equals(confirmation)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Xác nhận mật khẩu không khớp");
        }
        if (!password.matches("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu phải có 8-72 ký tự, gồm chữ và số");
        }
        if (passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }
    }

    /**
     * Tài khoản đang hoạt động có tên đăng nhập {@code username} và email {@code email}; không khớp thì báo lỗi chung
     * (không nói rõ sai tên đăng nhập hay sai email).
     */
    private User accountOwning(String username, String email) {
        return userRepository.findByUsername(username)
                .filter(User::isActive)
                .filter(user -> user.getDeletedAt() == null)
                .filter(user -> user.getEmail() != null && user.getEmail().trim().equalsIgnoreCase(email))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Mã số sinh viên hoặc email không đúng với thông tin trong hệ thống",
                        "RESET_ACCOUNT_MISMATCH",
                        null));
    }

    /** Email viết thường; sai định dạng thì 400. */
    private String normalizeEmail(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email không hợp lệ");
        }
        return normalized;
    }

    /** Email đã che một phần để hiển thị. */
    private String maskEmail(String email) {
        int separator = email.indexOf('@');
        String local = email.substring(0, separator);
        String visible = local.substring(0, Math.min(2, local.length()));
        return visible + "***" + email.substring(separator);
    }

    /** Băm SHA-256 mã xác nhận trước khi lưu/so sánh. */
    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((pepper + ":" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống");
        }
    }

    /** Lỗi mã xác nhận sai hoặc hết hạn. */
    private ApiException invalidCode() {
        return new ApiException(
                HttpStatus.BAD_REQUEST, "Mã xác thực không hợp lệ hoặc đã hết hạn", "RESET_CODE_INVALID", null);
    }
}
