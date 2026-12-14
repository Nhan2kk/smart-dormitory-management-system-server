package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý hóa đơn phát sinh từ sửa chữa, trả phòng và chuyển phòng. */
@Service
public class BillService {
    private final BillRepository billRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;
    private final BusinessNotifier notifier;
    private final StayTermFilterService stayTermFilter;

    /** Tạo dịch vụ hóa đơn. */
    public BillService(
            BillRepository billRepository,
            CurrentUserService currentUserService,
            AuditLogService auditLogService,
            BusinessNotifier notifier,
            StayTermFilterService stayTermFilter) {
        this.billRepository = billRepository;
        this.stayTermFilter = stayTermFilter;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
        this.notifier = notifier;
    }

    /** Tạo hóa đơn chi phí sửa chữa do sinh viên chịu; báo cho sinh viên. */
    @Transactional
    public Bill createFromSupportMaintenance(SupportMaintenanceRequest request, String createdBy) {
        Bill bill = new Bill();
        bill.setStudent(request.getStudent());
        bill.setStudentCode(request.getStudentCode());
        bill.setStudentName(request.getStudentName());
        bill.setBillType(BillType.MAINTENANCE_COST);
        bill.setSourceType(BillSourceType.SUPPORT_MAINTENANCE_REQUEST);
        bill.setSourceId(request.getId());
        bill.setTitle("Chi phí sửa chữa: " + request.getTitle());
        bill.setAmount(request.getCostAmount());
        bill.setStatus(BillStatus.PENDING);
        bill.setCreatedBy(createdBy);
        return billRepository.save(bill);
    }

    /** Tạo hóa đơn khoản thu phát sinh khi trả phòng; báo cho sinh viên. */
    @Transactional
    public Bill createFromCheckoutSettlement(
            RoomCheckoutRequest request, String title, String relatedAsset, BigDecimal amount, String createdBy) {
        Bill bill = new Bill();
        bill.setStudent(request.getStudent());
        bill.setStudentCode(request.getStudentCode());
        bill.setStudentName(request.getStudentName());
        bill.setBillType(BillType.CHECKOUT_SETTLEMENT);
        bill.setSourceType(BillSourceType.ROOM_CHECKOUT_REQUEST);
        bill.setSourceId(request.getId());
        bill.setTitle(title);
        bill.setRelatedAsset(relatedAsset);
        bill.setAmount(amount);
        bill.setStatus(BillStatus.PENDING);
        bill.setCreatedBy(createdBy);
        return billRepository.save(bill);
    }

    /** Tạo hóa đơn chênh lệch tiền phòng khi chuyển sang phòng đắt hơn; báo cho sinh viên. */
    @Transactional
    public Bill createFromRoomTransferSettlement(
            RoomTransferRequest request,
            String title,
            String relatedAsset,
            BigDecimal amount,
            OffsetDateTime dueDate,
            String createdBy) {
        Bill bill = new Bill();
        bill.setStudent(request.getStudent());
        bill.setStudentCode(request.getStudentCode());
        bill.setStudentName(request.getStudentName());
        bill.setBillType(BillType.ROOM_TRANSFER_SETTLEMENT);
        bill.setSourceType(BillSourceType.ROOM_TRANSFER_REQUEST);
        bill.setSourceId(request.getId());
        bill.setTitle(title);
        bill.setRelatedAsset(relatedAsset);
        bill.setAmount(amount);
        bill.setDueDate(dueDate);
        bill.setStatus(BillStatus.PENDING);
        bill.setCreatedBy(createdBy);
        return billRepository.save(bill);
    }

    /** Các hóa đơn của một nghiệp vụ nguồn. */
    @Transactional(readOnly = true)
    public List<Bill> findAllBySource(BillSourceType sourceType, String sourceId) {
        return billRepository.findBySourceTypeAndSourceId(sourceType, sourceId);
    }

    /** Hóa đơn của sinh viên đang đăng nhập theo trạng thái, mới nhất trước. */
    @Transactional(readOnly = true)
    public PageResponse<BillResponse> getMine(int page, int size, String status) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        BillStatus parsedStatus = parseStatusOrNull(status);
        Specification<Bill> specification = (root, query, cb) -> cb.equal(root.get("student").get("id"), studentId);
        if (parsedStatus != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), parsedStatus));
        }
        return PageResponse.from(billRepository.findAll(specification, pageable).map(BillResponse::from));
    }

    /** Chi tiết hóa đơn; sinh viên chỉ xem được hóa đơn của mình. */
    @Transactional(readOnly = true)
    public BillResponse getById(String id) {
        Bill bill = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        currentUserService.requireOwnerOrStaff(user, bill.studentId(), "Không tìm thấy hoá đơn");
        return BillResponse.from(bill);
    }

    /** Hóa đơn theo id; không có thì null. */
    @Transactional(readOnly = true)
    public BillResponse findByIdOrNull(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return billRepository.findById(id).map(BillResponse::from).orElse(null);
    }

    /** Phương thức thanh toán ghi trên hoá đơn được cấn trừ vào tiền hoàn trả phòng. */
    public static final String OFFSET_PAYMENT_METHOD = "Cấn trừ tiền hoàn trả phòng";

    private static final List<BillStatus> STATUS_ATTENTION_ORDER =
            List.of(BillStatus.PENDING, BillStatus.FAILED, BillStatus.PAID, BillStatus.CANCELLED);

    /** 1 nguồn (vd 1 RoomCheckoutRequest) có thể sinh nhiều Bill (nhiều extraCharges) — dùng cho
     * danh sách tổng hợp chỉ cần hiển thị 1 trạng thái thanh toán đại diện: ưu tiên bill còn cần
     * chú ý (pending/failed) trước, rồi mới đến paid/cancelled. */
    @Transactional(readOnly = true)
    public BillResponse findRepresentativeBySource(BillSourceType sourceType, String sourceId) {
        return billRepository.findBySourceTypeAndSourceId(sourceType, sourceId).stream()
                .min(Comparator.comparingInt(bill -> STATUS_ATTENTION_ORDER.indexOf(bill.getStatus())))
                .map(BillResponse::from)
                .orElse(null);
    }

    /** Tìm hóa đơn cho nhân viên theo sinh viên, trạng thái, loại, từ khóa; sắp theo cột bảng nếu có. */
    @Transactional(readOnly = true)
    public PageResponse<BillResponse> search(
            int page,
            int size,
            String studentId,
            String status,
            String billType,
            String keyword,
            String stayTermId,
            String sortBy,
            String sortDirection) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, ListSort.resolve(sortBy, sortDirection, Map.of(
                "id", "id",
                "billType", "billType",
                "student", "studentName",
                "studentCode", "studentCode",
                "title", "title",
                "amount", "amount",
                "date", "createdAt",
                "status", "status"), Sort.by(Sort.Direction.DESC, "createdAt")));
        Specification<Bill> specification =
                buildSpecification(normalize(studentId), parseStatusOrNull(status), parseBillTypeOrNull(billType), normalize(keyword));
        var term = stayTermFilter.window(stayTermId);
        if (term.isPresent()) {
            specification = specification.and(term.get().containsDateTime("createdAt"));
        }
        return PageResponse.from(billRepository.findAll(specification, pageable).map(BillResponse::from));
    }

    /** Mọi hóa đơn của một sinh viên. */
    @Transactional(readOnly = true)
    public List<Bill> findAllForStudent(String studentId) {
        return billRepository.findByStudent_Id(studentId);
    }

    /** Cấn trừ `credit` (tiền KTX phải hoàn cho sinh viên khi trả phòng) vào các hoá đơn còn nợ (pending/failed) của
     * sinh viên, hoá đơn cũ nhất trước. Hoá đơn được trừ đủ thì chuyển PAID (phương thức "Cấn trừ tiền hoàn trả phòng");
     * hoá đơn chỉ được trừ một phần thì giảm `amount` đi phần đã cấn trừ (ghi vào tiêu đề) và vẫn còn nợ.
     * CHỈ dùng cho yêu cầu trả phòng — các yêu cầu khác không cấn trừ. Trả về số tiền đã cấn trừ. */
    @Transactional
    public BigDecimal offsetDebtWithCredit(String studentId, BigDecimal credit) {
        if (credit == null || credit.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        List<Bill> debts = billRepository.findByStudent_Id(studentId).stream()
                .filter(bill -> bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.FAILED)
                .sorted(Comparator.comparing(Bill::getCreatedAt))
                .toList();
        BigDecimal remainingCredit = credit;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        for (Bill bill : debts) {
            if (remainingCredit.signum() <= 0) {
                break;
            }
            if (remainingCredit.compareTo(bill.getAmount()) >= 0) {
                remainingCredit = remainingCredit.subtract(bill.getAmount());
                bill.setStatus(BillStatus.PAID);
                bill.setPaymentMethod(OFFSET_PAYMENT_METHOD);
                bill.setPaidAt(now);
            } else {
                String suffix = " (đã cấn trừ " + remainingCredit.toPlainString() + "đ từ tiền hoàn trả phòng)";
                bill.setAmount(bill.getAmount().subtract(remainingCredit));
                if (bill.getTitle().length() + suffix.length() <= 255) {
                    bill.setTitle(bill.getTitle() + suffix);
                }
                remainingCredit = BigDecimal.ZERO;
            }
            billRepository.save(bill);
        }
        return credit.subtract(remainingCredit);
    }

    /** Tổng tiền các hóa đơn có trạng thái thuộc tập cho trước. */
    public BigDecimal sumByStatuses(List<Bill> bills, Set<BillStatus> statuses) {
        return bills.stream()
                .filter(bill -> statuses.contains(bill.getStatus()))
                .map(Bill::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Điều kiện tìm hóa đơn theo các bộ lọc. */
    private Specification<Bill> buildSpecification(
            String studentId, BillStatus status, BillType billType, String keyword) {
        Specification<Bill> specification = (root, query, cb) -> cb.conjunction();
        if (studentId != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("student").get("id"), studentId));
        }
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (billType != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("billType"), billType));
        }
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("studentName")), pattern),
                    cb.like(cb.lower(root.get("studentCode")), pattern)));
        }
        return specification;
    }

    /** Hóa đơn theo id; không thấy thì 404. */
    private Bill findOrThrow(String id) {
        return billRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hoá đơn"));
    }

    /** Chuỗi đã cắt khoảng trắng; rỗng thì null. */
    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private BillStatus parseStatusOrNull(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return BillStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    /** Loại hóa đơn lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private BillType parseBillTypeOrNull(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        return switch (value.trim()) {
            case "maintenanceCost" -> BillType.MAINTENANCE_COST;
            case "checkoutSettlement" -> BillType.CHECKOUT_SETTLEMENT;
            case "roomTransferSettlement" -> BillType.ROOM_TRANSFER_SETTLEMENT;
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "billType không hợp lệ");
        };
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
