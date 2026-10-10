package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentLedgerServiceTest {
    private static final OffsetDateTime OCT_10 = OffsetDateTime.of(2026, 10, 10, 3, 0, 0, 0, ZoneOffset.UTC);
    PaymentLedgerService service;

    @BeforeEach void setup() {
        PaymentLedgerSource registrations = new FixedSource(List.of(
                entry("REG-1", "registration", "A", PaymentLedgerStatus.PAID, 4_800_000, OCT_10, "transfer"),
                entry("REG-2", "registration", "B", PaymentLedgerStatus.UNPAID, 4_800_000, OCT_10.plusDays(1), null)));
        PaymentLedgerSource bills = new FixedSource(List.of(
                entry("BILL-1", "maintenanceCost", "A", PaymentLedgerStatus.OVERDUE, 200_000, OCT_10.minusDays(5), null),
                entry("BILL-2", "checkoutSettlement", "A", PaymentLedgerStatus.PAID, 350_000, OCT_10.minusDays(2), "cash")));
        service = new PaymentLedgerService(List.of(registrations, bills), mock(CurrentUserService.class));
    }

    @Test void receivablesMergeAllSourcesNewestFirst() {
        var page = service.searchReceivables(request(null, null, null, null));
        assertEquals(4, page.totalElements());
        assertEquals(List.of("REG-2", "REG-1", "BILL-2", "BILL-1"), page.content().stream().map(row -> row.id()).toList());
        assertEquals(4_800_000, page.content().get(1).collected());
        assertEquals(0, page.content().get(0).collected());
    }

    @Test void receivablesFilterByStatusChargeTypeAndBuilding() {
        assertEquals(1, service.searchReceivables(request("overdue", null, null, null)).totalElements());
        assertEquals(2, service.searchReceivables(request(null, "registration", null, null)).totalElements());
        assertEquals(3, service.searchReceivables(request(null, null, "A", null)).totalElements());
        assertEquals(1, service.searchReceivables(request(null, null, null, "bill-2")).totalElements());
    }

    @Test void summaryIgnoresStatusFilterAndSumsAmounts() {
        var summary = service.summarizeReceivables(request("paid", null, null, null));
        assertEquals(4, summary.total());
        assertEquals(2, summary.paid());
        assertEquals(1, summary.unpaid());
        assertEquals(1, summary.overdue());
        assertEquals(5_150_000, summary.collectedAmount());
        assertEquals(5_000_000, summary.outstandingAmount());
    }

    @Test void transactionsOnlyContainPaidEntriesAndFilterByMethodAndPaidDate() {
        assertEquals(2, service.searchTransactions(request(null, null, null, null)).totalElements());
        var cash = new PaymentLedgerSearchRequest(0, 20, null, null, null, null, "cash", null, null);
        assertEquals(List.of("BILL-2"), service.searchTransactions(cash).content().stream().map(row -> row.id()).toList());
        var octoberTenth = new PaymentLedgerSearchRequest(0, 20, null, null, null, null, null, "2026-10-10", "2026-10-10");
        assertEquals(List.of("REG-1"), service.searchTransactions(octoberTenth).content().stream().map(row -> row.id()).toList());
    }

    @Test void pagesAreSlicedOnTheServer() {
        var second = service.searchReceivables(new PaymentLedgerSearchRequest(1, 3, null, null, null, null, null, null, null));
        assertEquals(1, second.content().size());
        assertEquals(2, second.totalPages());
        assertEquals(true, second.last());
    }

    @Test void invalidFiltersAreRejected() {
        assertThrows(ApiException.class, () -> service.searchReceivables(request("lost", null, null, null)));
        assertThrows(ApiException.class, () -> service.searchReceivables(request(null, "parking", null, null)));
        assertThrows(ApiException.class, () -> service.searchTransactions(
                new PaymentLedgerSearchRequest(0, 20, null, null, null, null, null, "10/10/2026", null)));
    }

    private PaymentLedgerSearchRequest request(String status, String chargeType, String building, String keyword) {
        return new PaymentLedgerSearchRequest(0, 20, keyword, status, chargeType, building, null, null, null);
    }

    private PaymentLedgerEntry entry(String id, String chargeType, String building, PaymentLedgerStatus status,
            long amount, OffsetDateTime createdAt, String method) {
        boolean paid = status == PaymentLedgerStatus.PAID;
        return new PaymentLedgerEntry(id, id.startsWith("REG") ? "REGISTRATION" : "BILL", id, "Khoản " + id, "student-" + id,
                "SV" + id, "Sinh viên " + id, building + "101", building, chargeType, amount, createdAt,
                createdAt.plusDays(1), status, paid ? createdAt : null, method, paid ? "TX-" + id : null, null);
    }

    /** Nguồn khoản thu cố định cho test; lọc theo sinh viên bằng studentId của bản ghi. */
    record FixedSource(List<PaymentLedgerEntry> entries) implements PaymentLedgerSource {
        @Override public List<PaymentLedgerEntry> load() { return entries; }
        @Override public List<PaymentLedgerEntry> loadForStudent(String studentId) {
            return entries.stream().filter(entry -> entry.studentId().equals(studentId)).toList();
        }
    }
}
