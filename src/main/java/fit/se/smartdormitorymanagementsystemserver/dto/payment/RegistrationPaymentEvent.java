package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.OffsetDateTime;

public record RegistrationPaymentEvent(String registrationId, String attemptId, String status,
        String registrationStatus, OffsetDateTime paidAt, long amount) {}
