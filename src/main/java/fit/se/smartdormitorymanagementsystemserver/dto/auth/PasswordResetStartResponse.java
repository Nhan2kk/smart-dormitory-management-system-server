package fit.se.smartdormitorymanagementsystemserver.dto.auth;

/** Mã yêu cầu đặt lại và thời hạn của mã xác nhận đã gửi. */
public record PasswordResetStartResponse(
        String requestId, String maskedDestination, long expiresInSeconds) {}
