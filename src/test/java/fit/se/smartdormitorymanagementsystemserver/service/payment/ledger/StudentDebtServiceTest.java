package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerServiceTest.FixedSource;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StudentDebtServiceTest {
    /** 10:00 ngày 11/10/2026 giờ Việt Nam. */
    private static final Instant NOW = Instant.parse("2026-10-11T03:00:00Z");
    StudentDebtService service;

    @BeforeEach void setup() {
        OffsetDateTime now = NOW.atOffset(ZoneOffset.UTC);
        FixedSource sources = new FixedSource(List.of(
                entry("BILL-OVERDUE", "BILL", PaymentLedgerStatus.OVERDUE, 100_000, now.minusDays(3), null),
                entry("BILL-SOON", "BILL", PaymentLedgerStatus.UNPAID, 200_000, now.plusDays(2), null),
                entry("BILL-LATER", "BILL", PaymentLedgerStatus.UNPAID, 300_000, now.plusDays(20), null),
                entry("REG-EXPIRED", "REGISTRATION", PaymentLedgerStatus.OVERDUE, 4_800_000, now.minusHours(1), null),
                entry("BILL-PAID", "BILL", PaymentLedgerStatus.PAID, 50_000, now.minusDays(10), now.minusDays(9)),
                entry("REG-PAID-2025", "REGISTRATION", PaymentLedgerStatus.PAID, 4_000_000,
                        now.minusYears(1), now.minusYears(1)),
                otherStudent()));
        CurrentUserService currentUser = mock(CurrentUserService.class);
        Student student = new Student();
        student.setId("student-1");
        when(currentUser.getCurrentStudent()).thenReturn(student);
        service = new StudentDebtService(List.of(sources), currentUser, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test void summaryCountsOnlyTheStudentsOwnDebts() {
        var summary = service.summary();
        assertEquals(5_400_000, summary.outstandingAmount());
        assertEquals(4, summary.outstandingCount());
        assertEquals(4_900_000, summary.overdueAmount());
        assertEquals(2, summary.overdueCount());
        assertEquals(200_000, summary.dueSoonAmount());
        assertEquals(1, summary.dueSoonCount());
        assertEquals(4_050_000, summary.paidAmount());
        assertEquals(50_000, summary.paidThisYearAmount());
    }

    @Test void outstandingSortedOverdueFirstThenNearestDue() {
        var page = service.search(new StudentDebtSearchRequest(0, 20, "outstanding", null));
        assertEquals(List.of("BILL-OVERDUE", "REG-EXPIRED", "BILL-SOON", "BILL-LATER"),
                page.content().stream().map(StudentDebtResponse::id).toList());
        assertEquals(-3, page.content().get(0).daysLeft());
        assertTrue(page.content().get(2).dueSoon());
        assertFalse(page.content().get(3).dueSoon());
    }

    @Test void overdueBillStaysPayableButExpiredRegistrationDoesNot() {
        var rows = service.search(new StudentDebtSearchRequest(0, 20, "overdue", null)).content();
        assertTrue(rows.stream().filter(row -> row.id().equals("BILL-OVERDUE")).findFirst().orElseThrow().payable());
        assertFalse(rows.stream().filter(row -> row.id().equals("REG-EXPIRED")).findFirst().orElseThrow().payable());
    }

    @Test void paidHistoryNewestFirst() {
        var page = service.search(new StudentDebtSearchRequest(0, 20, "paid", null));
        assertEquals(List.of("BILL-PAID", "REG-PAID-2025"), page.content().stream().map(StudentDebtResponse::id).toList());
        assertFalse(page.content().get(0).payable());
    }

    @Test void invalidGroupIsRejected() {
        assertThrows(ApiException.class, () -> service.search(new StudentDebtSearchRequest(0, 20, "lost", null)));
    }

    private PaymentLedgerEntry entry(String id, String sourceType, PaymentLedgerStatus status, long amount,
            OffsetDateTime dueDate, OffsetDateTime paidAt) {
        return new PaymentLedgerEntry(id, sourceType, id, "Khoản " + id, "student-1", "SV001", "Sinh viên",
                "B202", "B", sourceType.equals("BILL") ? "maintenanceCost" : "registration", amount,
                dueDate.minusDays(1), dueDate, status, paidAt, paidAt == null ? null : "transfer", null, null);
    }

    private PaymentLedgerEntry otherStudent() {
        OffsetDateTime now = NOW.atOffset(ZoneOffset.UTC);
        return new PaymentLedgerEntry("BILL-OTHER", "BILL", "BILL-OTHER", "Khoản khác", "student-2", "SV002",
                "Người khác", "A101", "A", "maintenanceCost", 999_000, now, now.plusDays(1),
                PaymentLedgerStatus.UNPAID, null, null, null, null);
    }
}
