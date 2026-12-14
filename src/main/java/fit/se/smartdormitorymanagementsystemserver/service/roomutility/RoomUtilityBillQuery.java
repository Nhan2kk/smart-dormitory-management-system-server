package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ManagementSearch;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomUtilityBillStage;
import fit.se.smartdormitorymanagementsystemserver.enums.UtilityReportStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.service.ListSort;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermWindow;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện và thứ tự của danh sách hóa đơn điện nước ở màn BQL, chạy thẳng trong cơ sở dữ liệu để phân trang
 * ở máy chủ. Trạng thái hiển thị dùng đúng quy tắc của {@link RoomUtilityBill#computeStage()}.
 */
public final class RoomUtilityBillQuery {
    private static final String PAID = "PAID";
    private static final String OVERDUE = "OVERDUE";

    /** Cột bảng được phép sắp xếp và thuộc tính tương ứng. */
    private static final Map<String, String> SORTABLE = Map.of(
            "roomCode", "roomCode",
            "period", "periodTo",
            "amount", "amount",
            "dueAt", "dueAt");

    private final ManagementSearch search;
    private final Optional<StayTermWindow> term;
    private final Instant now;

    /** Truy vấn theo bộ lọc {@code search}, kỳ lưu trú {@code term} (rỗng = mọi kỳ) tại thời điểm {@code now}. */
    public RoomUtilityBillQuery(ManagementSearch search, Optional<StayTermWindow> term, Instant now) {
        this.search = search;
        this.term = term;
        this.now = now;
    }

    /** Trang cần đọc kèm thứ tự; mặc định kỳ mới nhất trước. */
    public Pageable pageable() {
        Sort sort = ListSort.resolve(
                search.sortBy(), search.sortDirection(), SORTABLE, Sort.by(Sort.Direction.DESC, "periodTo"));
        return PageRequest.of(search.page(), search.size(), sort);
    }

    /** Điều kiện lọc: phòng, nợ quá hạn, trạng thái, còn báo cáo chờ xét, kỳ lưu trú. */
    public Specification<RoomUtilityBill> specification() {
        return (root, query, cb) -> {
            Predicate all = cb.conjunction();
            if (search.roomId() != null && !search.roomId().isBlank()) {
                all = cb.and(all, cb.equal(root.get("room").get("id"), search.roomId()));
            }
            if (search.debtOnly()) {
                all = cb.and(all, cb.notEqual(root.get("status"), PAID), cb.lessThan(root.get("dueAt"), now));
            }
            if (search.stages() != null && !search.stages().isEmpty()) {
                all = cb.and(all, cb.or(search.stages().stream()
                        .map(stage -> stage(stage, root, cb))
                        .toArray(Predicate[]::new)));
            }
            if (Boolean.TRUE.equals(search.pendingReportsOnly())) {
                all = cb.and(all, cb.exists(pendingReports(root, query.subquery(String.class), cb)));
            }
            if (term.isPresent()) {
                all = cb.and(all,
                        cb.greaterThanOrEqualTo(root.get("periodFrom"), term.get().startAt().toInstant()),
                        cb.lessThan(root.get("periodFrom"), term.get().endExclusiveAt().toInstant()));
            }
            return all;
        };
    }

    /** Hóa đơn đang ở trạng thái hiển thị {@code stage}. */
    private static Predicate stage(RoomUtilityBillStage stage, Root<RoomUtilityBill> root, CriteriaBuilder cb) {
        Expression<String> status = root.get("status");
        Expression<Instant> paidAt = root.get("paidAt");
        Expression<Instant> lateUntil = cb.coalesce(root.<Instant>get("graceEndsAt"), root.<Instant>get("dueAt"));
        return switch (stage) {
            case UNPAID -> cb.and(cb.notEqual(status, PAID), cb.notEqual(status, OVERDUE));
            case OVERDUE -> cb.equal(status, OVERDUE);
            case PAID -> cb.and(cb.equal(status, PAID),
                    cb.or(cb.isNull(paidAt), cb.lessThanOrEqualTo(paidAt, lateUntil)));
            case PAID_LATE -> cb.and(cb.equal(status, PAID), cb.greaterThan(paidAt, lateUntil));
        };
    }

    /** Báo cáo chờ xét của hóa đơn (trạng thái chưa ghi được coi là chờ xét). */
    private static Subquery<String> pendingReports(
            Root<RoomUtilityBill> bill, Subquery<String> subquery, CriteriaBuilder cb) {
        Root<RoomUtilityReport> report = subquery.from(RoomUtilityReport.class);
        Expression<UtilityReportStatus> status = report.get("status");
        return subquery.select(report.get("id")).where(
                cb.equal(report.get("bill"), bill),
                cb.or(cb.isNull(status), cb.equal(status, UtilityReportStatus.PENDING)));
    }
}
