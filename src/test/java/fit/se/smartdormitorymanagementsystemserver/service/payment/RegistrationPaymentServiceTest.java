package fit.se.smartdormitorymanagementsystemserver.service.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RegistrationPaymentServiceTest {
    @Mock RegistrationRepository registrations;
    @Mock RegistrationPaymentAttemptRepository attempts;
    @Mock CurrentUserService currentUser;
    @Mock RegistrationService registrationService;
    @Mock PaymentCodeGenerator codes;
    @Mock VietQrUrlBuilder qrUrls;
    RegistrationPaymentService service;
    Registration registration;

    @BeforeEach void setup() {
        var properties = new SepayProperties();
        properties.setEnabled(true); properties.setBankCode("MBBank");
        properties.setBankAccountNumber("123456789"); properties.setAccountHolder("KTX");
        properties.setQrTtlMinutes(15); properties.setQrMinRemainingSeconds(60);
        service = new RegistrationPaymentService(properties, registrations, attempts, currentUser,
                registrationService, codes, qrUrls);
        registration = new Registration();
        registration.setId("REG-1"); registration.setStudent(EntityReferenceFixtures.reference(Student.class, "student-1"));
        registration.setStatus(RegistrationStatus.PENDING_PAYMENT);
        registration.setTotalAmount(new BigDecimal("4800000.00"));
        registration.setPaymentDeadline(OffsetDateTime.now(ZoneOffset.UTC).plusHours(24));
        Student student = new Student(); student.setId("student-1");
        lenient().when(currentUser.getCurrentStudent()).thenReturn(student);
        lenient().when(registrations.findLockedById("REG-1")).thenReturn(Optional.of(registration));
    }

    @Test void firstQrUsesBankAndExpectedAmount() {
        when(codes.next()).thenReturn("KTX7Q2M9KDA");
        when(attempts.save(any())).thenAnswer(call -> {
            RegistrationPaymentAttempt attempt = call.getArgument(0);
            attempt.setId("attempt-1"); return attempt;
        });
        var qr = service.initPayment("REG-1");
        assertEquals(4800000, qr.amount());
        assertEquals("KTX7Q2M9KDA", qr.transferContent());
        assertTrue(qr.qrExpiresAt().isBefore(registration.getPaymentDeadline()));
    }

    @Test void activeQrIsReused() {
        RegistrationPaymentAttempt active = attempt(OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(8));
        when(attempts.findFirstByRegistration_IdOrderByCreatedAtDesc("REG-1")).thenReturn(Optional.of(active));
        var qr = service.initPayment("REG-1");
        assertEquals("attempt-1", qr.attemptId());
        verify(attempts, never()).save(any());
    }

    @Test void expiredQrIsReplacedAndDeadlineCapsNewQr() {
        registration.setPaymentDeadline(OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(2));
        RegistrationPaymentAttempt old = attempt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        when(attempts.findFirstByRegistration_IdOrderByCreatedAtDesc("REG-1")).thenReturn(Optional.of(old));
        when(attempts.findByRegistration_IdAndStatus("REG-1", PaymentAttemptStatus.PENDING)).thenReturn(List.of(old));
        when(codes.next()).thenReturn("KTXABCDEFGH");
        when(attempts.save(any())).thenAnswer(call -> {
            RegistrationPaymentAttempt attempt = call.getArgument(0);
            if (attempt.getId() == null) attempt.setId("attempt-2");
            return attempt;
        });
        var qr = service.initPayment("REG-1");
        assertEquals(PaymentAttemptStatus.EXPIRED, old.getStatus());
        assertEquals("attempt-2", qr.attemptId());
        assertEquals(registration.getPaymentDeadline(), qr.qrExpiresAt());
    }

    @Test void refusesShortWindowAndOtherStudentsRegistration() {
        registration.setPaymentDeadline(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(30));
        assertThrows(ApiException.class, () -> service.initPayment("REG-1"));
        registration.setPaymentDeadline(OffsetDateTime.now(ZoneOffset.UTC).plusHours(1));
        registration.setStudent(EntityReferenceFixtures.reference(Student.class, "other-student"));
        assertEquals(404, assertThrows(ApiException.class, () -> service.initPayment("REG-1"))
                .getStatus().value());
    }

    private RegistrationPaymentAttempt attempt(OffsetDateTime expiresAt) {
        var attempt = new RegistrationPaymentAttempt();
        attempt.setId("attempt-1"); attempt.setRegistration(registration);
        attempt.setPaymentCode("KTX7Q2M9KDA"); attempt.setAmountVnd(4800000);
        attempt.setStatus(PaymentAttemptStatus.PENDING); attempt.setQrExpiresAt(expiresAt);
        return attempt;
    }
}
