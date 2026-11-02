package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

/** Sự kiện realtime khi trạng thái thanh toán lệ phí đăng ký thay đổi. */
public record RegistrationPaymentEvent(String registrationId, String attemptId, String status,
        String registrationStatus, OffsetDateTime paidAt, long amount) {}
