package fit.se.smartdormitorymanagementsystemserver.service.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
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
class BillPaymentServiceTest {
    @Mock BillRepository bills;
    @Mock BillPaymentAttemptRepository attempts;
    @Mock CurrentUserService currentUser;
    @Mock PaymentCodeGenerator codes;
    @Mock VietQrUrlBuilder qrUrls;
    BillPaymentService service;
    Bill bill;

    @BeforeEach void setup() {
        var properties = new SepayProperties();
        properties.setEnabled(true); properties.setBankCode("MBBank");
        properties.setBankAccountNumber("123456789"); properties.setAccountHolder("KTX");
        properties.setQrTtlMinutes(15);
        service = new BillPaymentService(properties, bills, attempts, currentUser, codes, qrUrls);
        bill = new Bill();
        bill.setId("BILL-1"); bill.setStudent(EntityReferenceFixtures.reference(Student.class, "student-1"));
        bill.setStatus(BillStatus.PENDING); bill.setAmount(new BigDecimal("200000.00"));
        Student student = new Student(); student.setId("student-1");
        lenient().when(currentUser.getCurrentStudent()).thenReturn(student);
        lenient().when(bills.findLockedById("BILL-1")).thenReturn(Optional.of(bill));
        lenient().when(attempts.save(any())).thenAnswer(call -> {
            BillPaymentAttempt attempt = call.getArgument(0);
            if (attempt.getId() == null) attempt.setId("attempt-new");
            return attempt;
        });
    }

    @Test void firstQrUsesBillAmountAndFifteenMinutes() {
        when(codes.next()).thenReturn("KTXBILL2345");
        var qr = service.initPayment("BILL-1");
        assertEquals("KTXBILL2345", qr.paymentCode());
        assertEquals(200_000, qr.amount());
        assertEquals("MBBank", qr.bankCode());
        assertTrue(qr.qrExpiresAt().isAfter(OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(14)));
    }

    @Test void validQrIsReusedOnReload() {
        BillPaymentAttempt current = attempt("KTXOLD23456", 200_000, OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        when(attempts.findFirstByBill_IdOrderByCreatedAtDesc("BILL-1")).thenReturn(Optional.of(current));
        assertEquals("KTXOLD23456", service.initPayment("BILL-1").paymentCode());
        verify(codes, never()).next();
    }

    @Test void changedBillAmountGetsNewCode() {
        BillPaymentAttempt current = attempt("KTXOLD23456", 300_000, OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        when(attempts.findFirstByBill_IdOrderByCreatedAtDesc("BILL-1")).thenReturn(Optional.of(current));
        when(attempts.findByBill_IdAndStatus("BILL-1", PaymentAttemptStatus.PENDING)).thenReturn(List.of(current));
        when(codes.next()).thenReturn("KTXNEW23456");
        assertEquals("KTXNEW23456", service.initPayment("BILL-1").paymentCode());
        assertEquals(PaymentAttemptStatus.EXPIRED, current.getStatus());
    }

    @Test void paidBillCannotCreateQr() {
        bill.setStatus(BillStatus.PAID);
        ApiException error = assertThrows(ApiException.class, () -> service.initPayment("BILL-1"));
        assertEquals(409, error.getStatus().value());
    }

    @Test void otherStudentsBillIsHidden() {
        bill.setStudent(EntityReferenceFixtures.reference(Student.class, "student-2"));
        ApiException error = assertThrows(ApiException.class, () -> service.initPayment("BILL-1"));
        assertEquals(404, error.getStatus().value());
    }

    private BillPaymentAttempt attempt(String code, long amount, OffsetDateTime expiresAt) {
        BillPaymentAttempt attempt = new BillPaymentAttempt();
        attempt.setId("attempt-" + code); attempt.setBill(bill); attempt.setPaymentCode(code);
        attempt.setAmountVnd(amount); attempt.setQrExpiresAt(expiresAt); attempt.setStatus(PaymentAttemptStatus.PENDING);
        return attempt;
    }
}
