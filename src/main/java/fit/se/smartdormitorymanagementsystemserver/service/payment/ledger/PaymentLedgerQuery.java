package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;

/** Bộ lọc đã kiểm tra hợp lệ cho danh sách khoản thu; tự lọc, sắp xếp và cắt trang. */
public class PaymentLedgerQuery {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> CHARGE_TYPES =
            Set.of("registration", "maintenanceCost", "checkoutSettlement", "roomTransferSettlement");
    private static final Set<String> METHODS = Set.of("transfer", "cash", "other");

    private final int page;
    private final int size;
    private final String keyword;
    private final PaymentLedgerStatus status;
    private final String chargeType;
    private final String building;
    private final String method;
    private final OffsetDateTime from;
    private final OffsetDateTime to;

    /** Kiểm tra và chuẩn hóa bộ lọc sổ thu (trạng thái, loại, khoảng ngày, từ khóa, phân trang). */
    public PaymentLedgerQuery(PaymentLedgerSearchRequest request) {
        PaymentLedgerSearchRequest value = request == null
                ? new PaymentLedgerSearchRequest(null, null, null, null, null, null, null, null, null, null, null) : request;
        page = value.page() == null ? 0 : value.page();
        size = value.size() == null ? 20 : value.size();
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        keyword = blank(value.keyword()) ? null : value.keyword().trim().toLowerCase(Locale.ROOT);
        status = parseStatus(value.status());
        chargeType = parseOption(value.chargeType(), CHARGE_TYPES, "chargeType");
        method = parseOption(value.method(), METHODS, "method");
        building = blank(value.building()) || "all".equalsIgnoreCase(value.building()) ? null : value.building().trim();
        from = parseDate(value.dateFrom(), false);
        to = parseDate(value.dateTo(), true);
    }

    /** Lọc theo mọi điều kiện; {@code dateOf} chọn mốc thời gian dùng cho khoảng ngày. */
    public Stream<PaymentLedgerEntry> filter(List<PaymentLedgerEntry> entries,
            Function<PaymentLedgerEntry, OffsetDateTime> dateOf, boolean withStatus) {
        return entries.stream()
                .filter(entry -> keyword == null || searchText(entry).contains(keyword))
                .filter(entry -> chargeType == null || chargeType.equals(entry.chargeType()))
                .filter(entry -> building == null || building.equals(entry.building()))
                .filter(entry -> method == null || method.equals(entry.method()))
                .filter(entry -> !withStatus || status == null || status == entry.status())
                .filter(entry -> inRange(dateOf.apply(entry)));
    }

    /** Trang cần lấy. */
    public int page() {
        return page;
    }

    /** Số dòng mỗi trang. */
    public int size() {
        return size;
    }

    /** Thời điểm nằm trong khoảng ngày lọc. */
    private boolean inRange(OffsetDateTime value) {
        if (from == null && to == null) return true;
        if (value == null) return false;
        return (from == null || !value.isBefore(from)) && (to == null || value.isBefore(to));
    }

    /** Chuỗi gộp các trường dùng để tìm từ khóa. */
    private String searchText(PaymentLedgerEntry entry) {
        return Stream.of(entry.code(), entry.studentCode(), entry.studentName(), entry.room(),
                        entry.transactionCode(), entry.referenceCode())
                .filter(Objects::nonNull)
                .map(text -> text.toLowerCase(Locale.ROOT))
                .reduce("", (left, right) -> left + " " + right);
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc. */
    private static PaymentLedgerStatus parseStatus(String value) {
        if (blank(value) || "all".equalsIgnoreCase(value)) return null;
        try {
            return PaymentLedgerStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    /** Giá trị lọc phải thuộc danh sách cho phép; rỗng hoặc all thì không lọc. */
    private static String parseOption(String value, Set<String> allowed, String field) {
        if (blank(value) || "all".equalsIgnoreCase(value)) return null;
        if (!allowed.contains(value.trim())) throw new ApiException(HttpStatus.BAD_REQUEST, field + " không hợp lệ");
        return value.trim();
    }

    /** Ngày theo giờ Việt Nam; mốc "đến ngày" lấy hết ngày đó (trước 0h ngày kế tiếp). */
    private static OffsetDateTime parseDate(String value, boolean endOfDay) {
        if (blank(value)) return null;
        try {
            LocalDate date = LocalDate.parse(value.trim());
            return (endOfDay ? date.plusDays(1) : date).atStartOfDay(VIETNAM).toOffsetDateTime();
        } catch (DateTimeParseException error) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày phải có dạng yyyy-MM-dd");
        }
    }

    /** Chuỗi rỗng hoặc null. */
    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
