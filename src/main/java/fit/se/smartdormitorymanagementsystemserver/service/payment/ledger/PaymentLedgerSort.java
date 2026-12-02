package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.text.Collator;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.http.HttpStatus;

/**
 * Thứ tự dòng sổ thu theo cột bảng quản lý thanh toán. Sổ thu được gộp trong bộ nhớ nên sắp bằng
 * {@link Comparator}; giá trị rỗng luôn xếp cuối, hòa thì theo mã dòng để phân trang ổn định.
 */
final class PaymentLedgerSort {
    private static final Comparator<String> TEXT =
            Comparator.nullsLast(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
    private static final Comparator<OffsetDateTime> TIME = Comparator.nullsLast(Comparator.naturalOrder());

    /** Cột chung của hai bảng khoản phải thu và giao dịch. */
    private static final Map<String, Comparator<PaymentLedgerEntry>> COMMON = Map.of(
            "studentCode", text(PaymentLedgerEntry::studentCode),
            "student", text(PaymentLedgerEntry::studentName),
            "room", text(PaymentLedgerEntry::room),
            "charge", text(PaymentLedgerEntry::chargeType),
            "amount", Comparator.comparingLong(PaymentLedgerEntry::amount),
            "status", Comparator.comparing(PaymentLedgerEntry::status));

    private static final Map<String, Comparator<PaymentLedgerEntry>> RECEIVABLES = with(Map.of(
            "code", text(PaymentLedgerEntry::code),
            "collected", Comparator.comparingLong(PaymentLedgerSort::collected),
            "remaining", Comparator.comparingLong(entry -> entry.amount() - collected(entry)),
            "dueDate", time(PaymentLedgerEntry::dueDate)));

    private static final Map<String, Comparator<PaymentLedgerEntry>> TRANSACTIONS = with(Map.of(
            "transactionCode", text(PaymentLedgerEntry::transactionCode),
            "time", time(PaymentLedgerEntry::paidAt),
            "method", text(PaymentLedgerEntry::method),
            "reference", text(PaymentLedgerEntry::referenceCode)));

    /** Lớp tiện ích, không tạo đối tượng. */
    private PaymentLedgerSort() {}

    /** Thứ tự bảng khoản phải thu; không chọn cột thì mới tạo trước. */
    static Comparator<PaymentLedgerEntry> receivables(String sortBy, String sortDirection) {
        return resolve(RECEIVABLES, sortBy, sortDirection, newestFirst(PaymentLedgerEntry::createdAt));
    }

    /** Thứ tự bảng giao dịch; không chọn cột thì mới thanh toán trước. */
    static Comparator<PaymentLedgerEntry> transactions(String sortBy, String sortDirection) {
        return resolve(TRANSACTIONS, sortBy, sortDirection, newestFirst(PaymentLedgerEntry::paidAt));
    }

    private static Comparator<PaymentLedgerEntry> resolve(Map<String, Comparator<PaymentLedgerEntry>> columns,
            String sortBy, String sortDirection, Comparator<PaymentLedgerEntry> fallback) {
        Comparator<PaymentLedgerEntry> order;
        if (sortBy == null || sortBy.isBlank()) {
            order = fallback;
        } else {
            order = columns.get(sortBy);
            if (order == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
            if (descending(sortDirection)) order = order.reversed();
        }
        return order.thenComparing(PaymentLedgerEntry::id, TEXT);
    }

    private static boolean descending(String sortDirection) {
        if (sortDirection == null || sortDirection.isBlank() || sortDirection.equalsIgnoreCase("asc")) return false;
        if (sortDirection.equalsIgnoreCase("desc")) return true;
        throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
    }

    private static long collected(PaymentLedgerEntry entry) {
        return entry.paid() ? entry.amount() : 0;
    }

    private static Comparator<PaymentLedgerEntry> text(Function<PaymentLedgerEntry, String> field) {
        return Comparator.comparing(field, TEXT);
    }

    private static Comparator<PaymentLedgerEntry> time(Function<PaymentLedgerEntry, OffsetDateTime> field) {
        return Comparator.comparing(field, TIME);
    }

    private static Comparator<PaymentLedgerEntry> newestFirst(Function<PaymentLedgerEntry, OffsetDateTime> field) {
        return Comparator.comparing(field, Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder()));
    }

    /** Ghép cột riêng của từng bảng với các cột chung. */
    private static Map<String, Comparator<PaymentLedgerEntry>> with(Map<String, Comparator<PaymentLedgerEntry>> own) {
        var all = new java.util.HashMap<>(COMMON);
        all.putAll(own);
        return Map.copyOf(all);
    }
}
