package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Cấn trừ tiền hoàn trả phòng vào nợ (BillService.offsetDebtWithCredit). */
class BillServiceOffsetTests {
    private static final String STUDENT = "student-1";

    private BillRepository billRepository;
    private BillService billService;

    @BeforeEach
    void setUp() {
        billRepository = mock(BillRepository.class);
        billService = new BillService(billRepository, mock(CurrentUserService.class),
                mock(AuditLogService.class), mock(BusinessNotifier.class));
    }

    private static Bill bill(String title, String amount, BillStatus status, int daysAgo) {
        Bill bill = new Bill();
        bill.setTitle(title);
        bill.setAmount(new BigDecimal(amount));
        bill.setStatus(status);
        bill.setCreatedAt(OffsetDateTime.now().minusDays(daysAgo));
        return bill;
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void creditCoversAllDebtsAndLeavesSurplusForPayout() {
        Bill a = bill("A", "100000", BillStatus.PENDING, 5);
        Bill b = bill("B", "150000", BillStatus.FAILED, 1);
        when(billRepository.findByStudent_Id(STUDENT)).thenReturn(List.of(b, a));

        BigDecimal applied = billService.offsetDebtWithCredit(STUDENT, new BigDecimal("9350000"));

        assertMoney("250000", applied);
        assertEquals(BillStatus.PAID, a.getStatus());
        assertEquals(BillStatus.PAID, b.getStatus());
        assertEquals(BillService.OFFSET_PAYMENT_METHOD, a.getPaymentMethod());
    }

    @Test
    void creditSmallerThanDebtPaysOldestFirstAndReducesTheNextBill() {
        Bill oldest = bill("Cũ", "100000", BillStatus.PENDING, 10);
        Bill newest = bill("Mới", "250000", BillStatus.PENDING, 1);
        when(billRepository.findByStudent_Id(STUDENT)).thenReturn(List.of(newest, oldest));

        BigDecimal applied = billService.offsetDebtWithCredit(STUDENT, new BigDecimal("180000"));

        assertMoney("180000", applied);
        assertEquals(BillStatus.PAID, oldest.getStatus());
        assertEquals(BillStatus.PENDING, newest.getStatus());
        assertMoney("170000", newest.getAmount());
        assertEquals(true, newest.getTitle().contains("đã cấn trừ 80000đ"));
    }

    @Test
    void paidAndCancelledBillsAreIgnoredAndZeroCreditChangesNothing() {
        Bill paid = bill("Đã trả", "100000", BillStatus.PAID, 3);
        Bill pending = bill("Nợ", "50000", BillStatus.PENDING, 2);
        when(billRepository.findByStudent_Id(STUDENT)).thenReturn(List.of(paid, pending));

        assertMoney("0", billService.offsetDebtWithCredit(STUDENT, BigDecimal.ZERO));
        assertEquals(BillStatus.PENDING, pending.getStatus());

        assertMoney("50000", billService.offsetDebtWithCredit(STUDENT, new BigDecimal("999999")));
        assertEquals(BillStatus.PAID, pending.getStatus());
        assertMoney("100000", paid.getAmount());
    }
}
