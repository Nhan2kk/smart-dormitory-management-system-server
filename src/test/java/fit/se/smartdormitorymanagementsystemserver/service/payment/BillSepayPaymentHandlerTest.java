package fit.se.smartdormitorymanagementsystemserver.service.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayReviewReason;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.BillPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BillSepayPaymentHandlerTest {
    @Mock BillPaymentAttemptRepository attempts;
    @Mock BillRepository bills;
    @Mock BillPaymentCompletion completion;
    @Mock RegistrationPaymentPublisher publisher;
    BillSepayPaymentHandler handler;
    Bill bill;
    BillPaymentAttempt attempt;

    @BeforeEach void setup() {
        handler = new BillSepayPaymentHandler(EntityReferenceFixtures.resolver(), attempts, bills, completion, publisher);
        bill = new Bill();
        bill.setId("BILL-1");
        bill.setStudent(EntityReferenceFixtures.reference(Student.class, "student-1"));
        bill.setStatus(BillStatus.PENDING);
        bill.setAmount(new BigDecimal("200000"));
        attempt = new BillPaymentAttempt();
        attempt.setId("attempt-1");
        attempt.setBill(bill);
        attempt.setPaymentCode("KTXBILL2345");
        attempt.setAmountVnd(200_000);
        attempt.setStatus(PaymentAttemptStatus.EXPIRED); // QR đã quá 15 phút vẫn nhận tiền.
        when(bills.findLockedById("BILL-1")).thenReturn(Optional.of(bill));
    }

    @Test void exactAmountMarksBillPaidAndNotifiesStudent() {
        BillPaymentAttempt other = new BillPaymentAttempt();
        other.setId("attempt-2");
        other.setStatus(PaymentAttemptStatus.PENDING);
        when(attempts.findByBill_IdAndStatus("BILL-1", PaymentAttemptStatus.PENDING)).thenReturn(List.of(other));
        when(completion.completeBySepay(eq(bill), eq("KTXBILL2345"), eq(7L), any())).thenReturn(bill);

        assertNull(handler.settle(attempt, 200_000, 7L));
        assertEquals(PaymentAttemptStatus.PAID, attempt.getStatus());
        assertEquals(7L, attempt.sepayTransactionId());
        assertEquals(PaymentAttemptStatus.EXPIRED, other.getStatus());
        verify(publisher).publishBill(eq("student-1"), any());
    }

    @Test void wrongAmountNeedsReview() {
        assertEquals(SepayReviewReason.AMOUNT_MISMATCH, handler.settle(attempt, 100_000, 7L));
        verify(completion, never()).completeBySepay(any(), any(), anyLong(), any());
    }

    @Test void billAmountChangedAfterQrNeedsReview() {
        bill.setAmount(new BigDecimal("150000")); // Cấn trừ tiền hoàn trả phòng sau khi tạo QR.
        assertEquals(SepayReviewReason.AMOUNT_MISMATCH, handler.settle(attempt, 200_000, 7L));
    }

    @Test void paidOrCancelledBillNeedsReview() {
        bill.setStatus(BillStatus.PAID);
        assertEquals(SepayReviewReason.ALREADY_PAID, handler.settle(attempt, 200_000, 7L));
        bill.setStatus(BillStatus.CANCELLED);
        assertEquals(SepayReviewReason.BILL_NOT_PAYABLE, handler.settle(attempt, 200_000, 8L));
        verify(completion, never()).completeBySepay(any(), any(), anyLong(), any());
    }
}
