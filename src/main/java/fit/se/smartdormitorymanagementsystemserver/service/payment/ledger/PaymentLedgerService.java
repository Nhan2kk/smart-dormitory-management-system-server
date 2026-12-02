package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentFilterOptionsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentTransactionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dữ liệu cho màn quản lý thanh toán: gộp mọi nguồn khoản thu của hệ thống (phí đăng ký KTX,
 * hoá đơn phát sinh) rồi lọc và phân trang. Quy mô dữ liệu KTX nhỏ nên gộp trong bộ nhớ.
 */
@Service
public class PaymentLedgerService {
    private final List<PaymentLedgerSource> sources;
    private final CurrentUserService currentUser;

    /** Tạo dịch vụ sổ thu gộp từ các nguồn (lệ phí đăng ký, hóa đơn). */
    public PaymentLedgerService(List<PaymentLedgerSource> sources, CurrentUserService currentUser) {
        this.sources = sources;
        this.currentUser = currentUser;
    }

    /** Các khoản phải thu theo bộ lọc; mới tạo trước hoặc theo cột bảng đã chọn. */
    @Transactional(readOnly = true)
    public PageResponse<ReceivableResponse> searchReceivables(PaymentLedgerSearchRequest request) {
        PaymentLedgerQuery query = start(request);
        List<PaymentLedgerEntry> rows = query.filter(loadAll(), PaymentLedgerEntry::createdAt, true)
                .sorted(PaymentLedgerSort.receivables(sortBy(request), sortDirection(request)))
                .toList();
        return page(rows, query, ReceivableResponse::from);
    }

    /** Đếm theo trạng thái với cùng bộ lọc (trừ trạng thái) để thẻ thống kê khớp danh sách. */
    @Transactional(readOnly = true)
    public ReceivableSummaryResponse summarizeReceivables(PaymentLedgerSearchRequest request) {
        PaymentLedgerQuery query = start(request);
        List<PaymentLedgerEntry> rows = query.filter(loadAll(), PaymentLedgerEntry::createdAt, false).toList();
        return new ReceivableSummaryResponse(
                rows.size(),
                count(rows, PaymentLedgerStatus.PAID),
                count(rows, PaymentLedgerStatus.UNPAID),
                count(rows, PaymentLedgerStatus.OVERDUE),
                rows.stream().filter(PaymentLedgerEntry::paid).mapToLong(PaymentLedgerEntry::amount).sum(),
                rows.stream().filter(entry -> !entry.paid()).mapToLong(PaymentLedgerEntry::amount).sum());
    }

    /** Các khoản đã thu theo bộ lọc; mới nhất trước hoặc theo cột bảng đã chọn. */
    @Transactional(readOnly = true)
    public PageResponse<PaymentTransactionResponse> searchTransactions(PaymentLedgerSearchRequest request) {
        PaymentLedgerQuery query = start(request);
        List<PaymentLedgerEntry> rows = query.filter(
                        loadAll().stream().filter(PaymentLedgerEntry::paid).toList(), PaymentLedgerEntry::paidAt, false)
                .sorted(PaymentLedgerSort.transactions(sortBy(request), sortDirection(request)))
                .toList();
        return page(rows, query, PaymentTransactionResponse::from);
    }

    /** Giá trị cho các ô lọc sổ thu. */
    @Transactional(readOnly = true)
    public PaymentFilterOptionsResponse filterOptions() {
        currentUser.requireStaff();
        return new PaymentFilterOptionsResponse(loadAll().stream()
                .map(PaymentLedgerEntry::building)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList());
    }

    private static String sortBy(PaymentLedgerSearchRequest request) {
        return request == null ? null : request.sortBy();
    }

    private static String sortDirection(PaymentLedgerSearchRequest request) {
        return request == null ? null : request.sortDirection();
    }

    /** Kiểm tra quyền nhân viên và đọc bộ lọc. */
    private PaymentLedgerQuery start(PaymentLedgerSearchRequest request) {
        currentUser.requireStaff();
        return new PaymentLedgerQuery(request);
    }

    /** Mọi dòng sổ thu từ các nguồn. */
    private List<PaymentLedgerEntry> loadAll() {
        return sources.stream().flatMap(source -> source.load().stream()).toList();
    }

    /** Số dòng theo trạng thái. */
    private long count(List<PaymentLedgerEntry> rows, PaymentLedgerStatus status) {
        return rows.stream().filter(entry -> entry.status() == status).count();
    }

    /** Cắt một trang từ danh sách đã lọc và chuyển kiểu. */
    private <T> PageResponse<T> page(List<PaymentLedgerEntry> rows, PaymentLedgerQuery query,
            Function<PaymentLedgerEntry, T> mapper) {
        int fromIndex = Math.min(query.page() * query.size(), rows.size());
        int toIndex = Math.min(fromIndex + query.size(), rows.size());
        int totalPages = (int) Math.ceil(rows.size() / (double) query.size());
        return new PageResponse<>(
                rows.subList(fromIndex, toIndex).stream().map(mapper).toList(),
                query.page(),
                query.size(),
                rows.size(),
                totalPages,
                query.page() == 0,
                query.page() + 1 >= totalPages);
    }
}
