package fit.se.smartdormitorymanagementsystemserver.service.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayReviewReason;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository;
import fit.se.smartdormitorymanagementsystemserver.service.BusinessNotifier;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SepayWebhookServiceTest {
    @Mock SepayTransactionRepository transactions;
    @Mock RegistrationPaymentAttemptRepository attempts;
    @Mock RegistrationRepository registrations;
    @Mock RegistrationService registrationService;
    @Mock RegistrationPaymentPublisher publisher;
    @Mock BusinessNotifier notifier;
    @Mock EntityManager entityManager;
    @Mock BillSepayPaymentHandler billPayments;
    SepayWebhookService service;
    Registration registration;
    RegistrationPaymentAttempt attempt;

    @BeforeEach void setup() {
        var properties = new SepayProperties();
        properties.setBankAccountNumber("123456789");
        properties.setPaymentCodePrefix("KTX");
        service = new SepayWebhookService(EntityReferenceFixtures.resolver(), properties, new ObjectMapper(), transactions, attempts,
                registrations, registrationService, publisher, notifier, entityManager, billPayments);
        lenient().when(transactions.insertIfAbsent(anyLong(), anyString(), any())).thenReturn(1);
        lenient().when(entityManager.find(eq(SepayTransaction.class), anyLong())).thenAnswer(call -> {
            SepayTransaction tx = new SepayTransaction();
            tx.setId(call.getArgument(1));
            return tx;
        });
        registration = new Registration();
        registration.setId("REG-1"); registration.setStudent(EntityReferenceFixtures.reference(Student.class, "student-1"));
        registration.setStatus(RegistrationStatus.PENDING_PAYMENT);
        attempt = new RegistrationPaymentAttempt();
        attempt.setId("attempt-1"); attempt.setRegistration(registration);
        attempt.setPaymentCode("KTX7Q2M9KDA"); attempt.setAmountVnd(4800000);
        attempt.setStatus(PaymentAttemptStatus.EXPIRED); // Old QR still pays while hold remains.
    }

    @Test void matchingOldQrApprovesOnlyOnce() {
        when(attempts.findByPaymentCode("KTX7Q2M9KDA")).thenReturn(Optional.of(attempt));
        when(registrations.findLockedById("REG-1")).thenReturn(Optional.of(registration));
        when(attempts.findByRegistration_IdAndStatus("REG-1", PaymentAttemptStatus.PENDING)).thenReturn(List.of());
        service.handle(payload(1, "KTX7Q2M9KDA", 4800000, "in"));
        assertEquals(PaymentAttemptStatus.PAID, attempt.getStatus());
        verify(registrationService).confirmPaidBySepay(registration, attempt, 1L);
        ArgumentCaptor<SepayTransaction> saved = ArgumentCaptor.forClass(SepayTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertEquals(SepayTransactionStatus.MATCHED, saved.getValue().getProcessingStatus());

        when(transactions.existsById(1L)).thenReturn(true);
        service.handle(payload(1, "KTX7Q2M9KDA", 4800000, "in"));
        verify(registrationService, times(1)).confirmPaidBySepay(registration, attempt, 1L);
    }

    @Test void amountMismatchGoesToReview() {
        when(attempts.findByPaymentCode("KTX7Q2M9KDA")).thenReturn(Optional.of(attempt));
        when(registrations.findLockedById("REG-1")).thenReturn(Optional.of(registration));
        service.handle(payload(2, "KTX7Q2M9KDA", 1000, "in"));
        ArgumentCaptor<SepayTransaction> saved = ArgumentCaptor.forClass(SepayTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertEquals(SepayReviewReason.AMOUNT_MISMATCH, saved.getValue().getReviewReason());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void outgoingTransferIsNotStored() {
        service.handle(payload(3, "KTX7Q2M9KDA", 4800000, "out"));
        verify(transactions, never()).insertIfAbsent(anyLong(), anyString(), any());
        verify(transactions, never()).saveAndFlush(any());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void transferWithoutSystemCodeIsNotStored() {
        byte[] body = "{\"id\":4,\"content\":\"khong co ma\",\"accountNumber\":\"123456789\",\"transferAmount\":4800000,\"transferType\":\"in\"}"
                .getBytes(StandardCharsets.UTF_8);
        service.handle(body);
        verify(transactions, never()).insertIfAbsent(anyLong(), anyString(), any());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void unknownCodeIsNotStored() {
        when(attempts.findByPaymentCode("KTXZZZZZZZZ")).thenReturn(Optional.empty());
        service.handle(payload(7, "KTXZZZZZZZZ", 4800000, "in"));
        verify(transactions, never()).insertIfAbsent(anyLong(), anyString(), any());
        verify(notifier, never()).staff(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test void otherBankAccountIsNotStored() {
        byte[] body = ("{\"id\":8,\"code\":\"KTX7Q2M9KDA\",\"content\":\"KTX7Q2M9KDA\",\"accountNumber\":\"999\","
                + "\"transferAmount\":4800000,\"transferType\":\"in\"}").getBytes(StandardCharsets.UTF_8);
        service.handle(body);
        verify(transactions, never()).insertIfAbsent(anyLong(), anyString(), any());
    }

    @Test void expiredRegistrationRequiresManualReview() {
        registration.setStatus(RegistrationStatus.EXPIRED);
        when(attempts.findByPaymentCode("KTX7Q2M9KDA")).thenReturn(Optional.of(attempt));
        when(registrations.findLockedById("REG-1")).thenReturn(Optional.of(registration));
        service.handle(payload(5, "KTX7Q2M9KDA", 4800000, "in"));
        ArgumentCaptor<SepayTransaction> saved = ArgumentCaptor.forClass(SepayTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertEquals(SepayReviewReason.REGISTRATION_NOT_PENDING, saved.getValue().getReviewReason());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void concurrentDuplicateInsertIsAcknowledgedWithoutProcessing() {
        when(attempts.findByPaymentCode("KTX7Q2M9KDA")).thenReturn(Optional.of(attempt));
        when(transactions.insertIfAbsent(anyLong(), anyString(), any())).thenReturn(0);
        service.handle(payload(6, "KTX7Q2M9KDA", 4800000, "in"));
        verify(entityManager, never()).find(eq(SepayTransaction.class), anyLong());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void billCodeIsSettledThroughBillHandler() {
        var bill = new Bill();
        bill.setId("BILL-1");
        var billAttempt = new BillPaymentAttempt();
        billAttempt.setId("bill-attempt-1"); billAttempt.setBill(bill); billAttempt.setPaymentCode("KTXBILL2345");
        when(attempts.findByPaymentCode("KTXBILL2345")).thenReturn(Optional.empty());
        when(billPayments.findAttempt("KTXBILL2345")).thenReturn(Optional.of(billAttempt));
        when(billPayments.settle(billAttempt, 200000, 9L)).thenReturn(null);
        service.handle(payload(9, "KTXBILL2345", 200000, "in"));
        ArgumentCaptor<SepayTransaction> saved = ArgumentCaptor.forClass(SepayTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertEquals(SepayTransactionStatus.MATCHED, saved.getValue().getProcessingStatus());
        assertEquals("BILL-1", saved.getValue().billId());
        verify(registrationService, never()).confirmPaidBySepay(any(), any(), anyLong());
    }

    @Test void billAmountMismatchGoesToReview() {
        var bill = new Bill();
        bill.setId("BILL-1");
        var billAttempt = new BillPaymentAttempt();
        billAttempt.setId("bill-attempt-1"); billAttempt.setBill(bill); billAttempt.setPaymentCode("KTXBILL2345");
        when(billPayments.findAttempt("KTXBILL2345")).thenReturn(Optional.of(billAttempt));
        when(billPayments.settle(billAttempt, 1000, 10L)).thenReturn(SepayReviewReason.AMOUNT_MISMATCH);
        service.handle(payload(10, "KTXBILL2345", 1000, "in"));
        ArgumentCaptor<SepayTransaction> saved = ArgumentCaptor.forClass(SepayTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertEquals(SepayReviewReason.AMOUNT_MISMATCH, saved.getValue().getReviewReason());
    }

    @Test void roomUtilityCodeUsesOriginalRoomBillAndPersistsReviewLink() throws Exception {
        var roomAttempts=mock(fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityPaymentAttemptRepository.class);
        var roomService=mock(fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService.class);
        for(var entry:java.util.Map.of("roomAttempts",(Object)roomAttempts,"roomUtilities",(Object)roomService).entrySet()){
            var field=SepayWebhookService.class.getDeclaredField(entry.getKey());field.setAccessible(true);field.set(service,entry.getValue());
        }
        var a=new RoomUtilityPaymentAttempt();a.setId("attempt-room");a.setBill(EntityReferenceFixtures.reference(RoomUtilityBill.class, "room-bill"));
        when(roomAttempts.findByPaymentCode("KTX02345678")).thenReturn(Optional.of(a));
        when(roomService.settle(a,1000,11L)).thenReturn(SepayReviewReason.AMOUNT_MISMATCH);
        service.handle(payload(11,"KTX02345678",1000,"in"));
        ArgumentCaptor<SepayTransaction> saved=ArgumentCaptor.forClass(SepayTransaction.class);verify(transactions).saveAndFlush(saved.capture());
        assertEquals("room-bill",saved.getValue().roomUtilityBillId());assertEquals(SepayReviewReason.AMOUNT_MISMATCH,saved.getValue().getReviewReason());
        verifyNoInteractions(registrationService);verify(billPayments,never()).settle(any(),anyLong(),anyLong());
    }

    private byte[] payload(long id, String code, long amount, String type) {
        return ("{\"id\":" + id + ",\"code\":\"" + code + "\",\"content\":\"" + code
                + "\",\"accountNumber\":\"123456789\",\"transferAmount\":" + amount
                + ",\"transferType\":\"" + type + "\"}").getBytes(StandardCharsets.UTF_8);
    }
}
