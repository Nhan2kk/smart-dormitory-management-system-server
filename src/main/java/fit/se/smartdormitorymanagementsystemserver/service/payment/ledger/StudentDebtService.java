package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Màn công nợ của sinh viên: mọi khoản phải trả của chính sinh viên (phí đăng ký KTX đang chờ thanh toán,
 * hoá đơn phát sinh) và lịch sử đã thanh toán, dùng chung nguồn dữ liệu với màn quản lý thanh toán.
 */
@Service
public class StudentDebtService {
    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    static final int DUE_SOON_DAYS = 7;
    private static final Set<String> GROUPS = Set.of("outstanding", "overdue", "dueSoon", "paid", "all");
    private static final Set<String> CHARGE_TYPES =
            Set.of("registration", "maintenanceCost", "checkoutSettlement", "roomTransferSettlement");

    /** Thứ tự trạng thái khi sắp xếp theo cột trạng thái: quá hạn → chưa trả → đã trả. */
    private static final Map<String, Integer> STATUS_RANK = Map.of("overdue", 0, "unpaid", 1, "paid", 2);
    /** Khóa cột của bảng công nợ được phép sắp xếp và giá trị so sánh tương ứng. */
    private static final Map<String, Function<StudentDebtResponse, Comparable<?>>> SORT_VALUES = Map.of(
            "item", debt -> debt.title() == null ? "" : debt.title().toLowerCase(Locale.ROOT),
            "amount", StudentDebtResponse::amount,
            "dueDate", StudentDebtResponse::dueDate,
            "paidAt", StudentDebtResponse::paidAt,
            "status", debt -> STATUS_RANK.getOrDefault(debt.status(), 1));

    private final List<PaymentLedgerSource> sources;
    private final CurrentUserService currentUser;
    private final Clock clock;

    /** Tạo dịch vụ công nợ sinh viên dùng đồng hồ hệ thống. */
    @Autowired
    public StudentDebtService(List<PaymentLedgerSource> sources, CurrentUserService currentUser) {
        this(sources, currentUser, Clock.systemUTC());
    }

    /** Tạo dịch vụ công nợ với đồng hồ cho trước (để kiểm thử). */
    StudentDebtService(List<PaymentLedgerSource> sources, CurrentUserService currentUser, Clock clock) {
        this.sources = sources;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Tổng nợ, số khoản quá hạn và sắp đến hạn của sinh viên đang đăng nhập. */
    @Transactional(readOnly = true)
    public StudentDebtSummaryResponse summary() {
        List<StudentDebtResponse> debts = loadMine();
        int year = LocalDate.now(clock.withZone(VIETNAM)).getYear();
        List<StudentDebtResponse> outstanding = debts.stream().filter(this::outstanding).toList();
        List<StudentDebtResponse> overdue = debts.stream().filter(debt -> "overdue".equals(debt.status())).toList();
        List<StudentDebtResponse> dueSoon = debts.stream().filter(StudentDebtResponse::dueSoon).toList();
        List<StudentDebtResponse> paid = debts.stream().filter(debt -> "paid".equals(debt.status())).toList();
        return new StudentDebtSummaryResponse(
                sum(outstanding), outstanding.size(),
                sum(overdue), overdue.size(),
                sum(dueSoon), dueSoon.size(),
                sum(paid), paid.size(),
                sum(paid.stream().filter(debt -> debt.paidAt() != null
                        && debt.paidAt().atZoneSameInstant(VIETNAM).getYear() == year).toList()));
    }

    /** Các khoản của sinh viên theo nhóm (chưa trả, quá hạn, sắp hạn, đã trả), phân trang. */
    @Transactional(readOnly = true)
    public PageResponse<StudentDebtResponse> search(StudentDebtSearchRequest request) {
        StudentDebtSearchRequest value = request == null ? new StudentDebtSearchRequest(null, null, null, null) : request;
        int page = value.page() == null ? 0 : value.page();
        int size = value.size() == null ? 20 : value.size();
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        String group = value.group() == null || value.group().isBlank() ? "all" : value.group().trim();
        if (!GROUPS.contains(group)) throw new ApiException(HttpStatus.BAD_REQUEST, "group không hợp lệ");
        String chargeType = value.chargeType() == null || value.chargeType().isBlank()
                || "all".equalsIgnoreCase(value.chargeType()) ? null : value.chargeType().trim();
        if (chargeType != null && !CHARGE_TYPES.contains(chargeType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "chargeType không hợp lệ");
        }
        List<StudentDebtResponse> rows = loadMine().stream()
                .filter(groupFilter(group))
                .filter(debt -> chargeType == null || chargeType.equals(debt.chargeType()))
                .sorted(order(value.sortBy(), value.sortDirection()))
                .toList();
        int from = Math.min(page * size, rows.size());
        int to = Math.min(from + size, rows.size());
        int totalPages = (int) Math.ceil(rows.size() / (double) size);
        return new PageResponse<>(rows.subList(from, to), page, size, rows.size(), totalPages, page == 0,
                page + 1 >= totalPages);
    }

    /** Mọi khoản của sinh viên đang đăng nhập từ các nguồn sổ thu. */
    private List<StudentDebtResponse> loadMine() {
        String studentId = currentUser.getCurrentStudent().getId();
        LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
        return sources.stream()
                .flatMap(source -> source.loadForStudent(studentId).stream())
                .map(entry -> toDebt(entry, today))
                .toList();
    }

    /** Một khoản nợ kèm số ngày còn lại tới hạn. */
    private StudentDebtResponse toDebt(PaymentLedgerEntry entry, LocalDate today) {
        Integer daysLeft = entry.dueDate() == null ? null
                : (int) ChronoUnit.DAYS.between(today, entry.dueDate().atZoneSameInstant(VIETNAM).toLocalDate());
        boolean open = !entry.paid();
        boolean dueSoon = open && entry.status() != PaymentLedgerStatus.OVERDUE
                && daysLeft != null && daysLeft <= DUE_SOON_DAYS;
        return new StudentDebtResponse(
                entry.id(),
                entry.sourceType(),
                entry.code(),
                entry.title(),
                entry.chargeType(),
                entry.amount(),
                entry.status().toWireValue(),
                dueSoon,
                daysLeft,
                entry.dueDate(),
                entry.createdAt(),
                entry.paidAt(),
                entry.method(),
                entry.transactionCode(),
                entry.referenceCode(),
                // Phí đăng ký quá hạn giữ chỗ không trả được nữa; hoá đơn quá hạn vẫn phải trả.
                open && !("REGISTRATION".equals(entry.sourceType()) && entry.status() == PaymentLedgerStatus.OVERDUE));
    }

    /** Khoản chưa trả. */
    private boolean outstanding(StudentDebtResponse debt) {
        return !"paid".equals(debt.status());
    }

    /** Bộ lọc theo nhóm khoản. */
    private Predicate<StudentDebtResponse> groupFilter(String group) {
        return switch (group.toLowerCase(Locale.ROOT)) {
            case "outstanding" -> this::outstanding;
            case "overdue" -> debt -> "overdue".equals(debt.status());
            case "duesoon" -> StudentDebtResponse::dueSoon;
            case "paid" -> debt -> "paid".equals(debt.status());
            default -> debt -> true;
        };
    }

    /**
     * Sắp xếp theo cột người dùng bấm (giá trị rỗng luôn xuống cuối); không chọn cột thì dùng thứ tự
     * mặc định. Thêm mã khoản để thứ tự giữa các trang ổn định.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Comparator<StudentDebtResponse> order(String sortBy, String sortDirection) {
        if (sortBy == null || sortBy.isBlank()) return order();
        Function<StudentDebtResponse, Comparable<?>> value = SORT_VALUES.get(sortBy);
        if (value == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Cột sắp xếp không hợp lệ");
        boolean descending;
        if (sortDirection == null || sortDirection.isBlank() || "asc".equalsIgnoreCase(sortDirection)) {
            descending = false;
        } else if ("desc".equalsIgnoreCase(sortDirection)) {
            descending = true;
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chiều sắp xếp không hợp lệ");
        }
        Comparator<Comparable> natural = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Comparator<StudentDebtResponse> byColumn =
                Comparator.comparing(debt -> (Comparable) value.apply(debt), Comparator.nullsLast(natural));
        return byColumn.thenComparing(debt -> debt.sourceType() + ":" + debt.id());
    }

    /** Còn nợ lên trước (quá hạn trước, rồi hạn gần nhất); đã thanh toán sau, mới nhất trước. */
    private Comparator<StudentDebtResponse> order() {
        Comparator<StudentDebtResponse> openFirst = Comparator.comparing(debt -> "paid".equals(debt.status()));
        Comparator<StudentDebtResponse> byDue = Comparator.comparing(StudentDebtResponse::daysLeft,
                Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<StudentDebtResponse> byPaid = Comparator.comparing(StudentDebtResponse::paidAt,
                Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder()));
        return openFirst.thenComparing((left, right) -> "paid".equals(left.status())
                ? byPaid.compare(left, right) : byDue.compare(left, right));
    }

    /** Tổng số tiền các khoản. */
    private long sum(List<StudentDebtResponse> debts) {
        return debts.stream().mapToLong(StudentDebtResponse::amount).sum();
    }
}
