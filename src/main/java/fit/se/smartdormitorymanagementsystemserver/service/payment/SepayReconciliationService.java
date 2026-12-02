package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BillRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentStudentDirectory;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import fit.se.smartdormitorymanagementsystemserver.service.ListSort;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đối soát SePay: chỉ giao dịch thuộc hệ thống (đã gắn với một lần tạo QR thanh toán), gồm cả
 * giao dịch thành công lẫn giao dịch cần xử lý (sai tiền, đơn đã hết hạn, chuyển hai lần).
 */
@Service
public class SepayReconciliationService {
    private final SnapshotLocationResolver locations;

    private final SepayTransactionRepository transactions;
    private final RegistrationPaymentAttemptRepository attempts;
    private final BillPaymentAttemptRepository billAttempts;
    private final RegistrationRepository registrations;
    private final BillRepository bills;
    private final StudentRepository students;
    private final PaymentStudentDirectory directory;
    private final CurrentUserService currentUser;
    private final AuditLogService audit;

    @Autowired
    private RoomUtilityPaymentAttemptRepository roomAttempts;
    @Autowired
    private RoomUtilityBillRepository roomBills;

    /** Tạo dịch vụ đối soát giao dịch SePay. */
    public SepayReconciliationService(SnapshotLocationResolver locations, SepayTransactionRepository transactions,
            RegistrationPaymentAttemptRepository attempts, BillPaymentAttemptRepository billAttempts,
            RegistrationRepository registrations, BillRepository bills, StudentRepository students,
            PaymentStudentDirectory directory, CurrentUserService currentUser, AuditLogService audit) {
        this.locations = locations;
        this.transactions = transactions;
        this.attempts = attempts;
        this.billAttempts = billAttempts;
        this.registrations = registrations;
        this.bills = bills;
        this.students = students;
        this.directory = directory;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    /** Giao dịch SePay theo trạng thái xử lý và từ khóa, kèm thông tin khoản đã khớp. */
    @Transactional(readOnly = true)
    public PageResponse<SepayReconciliationResponse> search(Integer page, Integer size, String status, String keyword) {
        return search(page, size, status, keyword, null, null);
    }

    /** Như trên, sắp theo cột bảng đối soát (giao dịch, mã thanh toán, số tiền, trạng thái, lý do) nếu có. */
    @Transactional(readOnly = true)
    public PageResponse<SepayReconciliationResponse> search(
            Integer page, Integer size, String status, String keyword, String sortBy, String sortDirection) {
        currentUser.requireStaff();
        int pageIndex = page == null ? 0 : page;
        int pageSize = size == null ? 20 : size;
        if (pageIndex < 0 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        Page<SepayTransaction> found = transactions.findAll(
                specification(parseStatus(status), keyword),
                PageRequest.of(pageIndex, pageSize, ListSort.resolve(sortBy, sortDirection, Map.of(
                        "transaction", "receivedAt",
                        "paymentCode", "code",
                        "amount", "transferAmount",
                        "status", "processingStatus",
                        "reason", "reviewReason"), Sort.by(Sort.Direction.DESC, "receivedAt"))));
        return PageResponse.from(enrich(found));
    }

    /** Số giao dịch theo trạng thái đối soát. */
    @Transactional(readOnly = true)
    public SepayReconciliationSummaryResponse summary() {
        currentUser.requireStaff();
        return new SepayReconciliationSummaryResponse(
                transactions.countByAttemptIdIsNotNull(),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.MATCHED),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.REVIEW_REQUIRED),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.RESOLVED));
    }

    /** Đánh dấu đã xử lý tay một giao dịch cần xem xét, ghi người xử lý và ghi chú. */
    @Transactional
    public SepayReconciliationResponse resolve(long id, String note) {
        currentUser.requireStaff();
        if (note == null || note.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập ghi chú cách xử lý");
        }
        var actor = currentUser.getCurrentUser();
        SepayTransaction tx = transactions.findById(id)
                .filter(row -> row.getAttemptId() != null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy giao dịch"));
        if (tx.getProcessingStatus() != SepayTransactionStatus.REVIEW_REQUIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "Giao dịch không ở trạng thái cần xử lý");
        }
        tx.setProcessingStatus(SepayTransactionStatus.RESOLVED);
        tx.setResolvedBy(actor.getUsername());
        tx.setResolvedAt(OffsetDateTime.now(ZoneOffset.UTC));
        tx.setResolutionNote(note.trim());
        transactions.save(tx);
        audit.recordSuccessAfterCommit(AuditLogService.REGISTRATION_CATEGORY, "DOI_SOAT_SEPAY",
                "Đối soát giao dịch SePay", "SEPAY_TRANSACTION", String.valueOf(id), String.valueOf(id),
                Map.of("status", SepayTransactionStatus.REVIEW_REQUIRED.name()),
                Map.of("status", SepayTransactionStatus.RESOLVED.name()), actor, Map.of("note", note.trim()));
        return enrich(List.of(tx)).get(0);
    }

    /** Điều kiện lọc theo trạng thái và từ khóa (mã, nội dung, sinh viên). */
    private Specification<SepayTransaction> specification(SepayTransactionStatus status, String keyword) {
        List<String> studentIds = keyword == null || keyword.isBlank() ? List.of() : studentsMatching(keyword);
        List<String> registrationIds = studentIds.isEmpty() ? List.of()
                : registrations.findByStudent_IdIn(studentIds).stream().map(Registration::getId).toList();
        List<String> studentBillIds = studentIds.stream()
                .flatMap(studentId -> bills.findByStudent_Id(studentId).stream()).map(Bill::getId).toList();
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNotNull(root.get("attemptId")));
            if (status != null) predicates.add(cb.equal(root.get("processingStatus"), status));
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                List<Predicate> any = new ArrayList<>(List.of(
                        cb.like(cb.lower(root.<String>get("code")), like),
                        cb.like(cb.lower(root.<String>get("content")), like),
                        cb.like(cb.lower(root.<String>get("referenceCode")), like),
                        cb.like(cb.lower(root.get("registration").get("id")), like),
                        cb.like(cb.lower(root.get("bill").get("id")), like),
                        cb.like(cb.lower(root.get("roomUtilityBill").get("id")), like)));
                if (keyword.trim().chars().allMatch(Character::isDigit)) {
                    any.add(cb.equal(root.get("id"), Long.parseLong(keyword.trim())));
                }
                if (!registrationIds.isEmpty()) any.add(root.get("registration").get("id").in(registrationIds));
                if (!studentBillIds.isEmpty()) any.add(root.get("bill").get("id").in(studentBillIds));
                if (!studentIds.isEmpty()) {
                    // Giao dịch điện nước: tìm theo sinh viên đã trả tiền của hóa đơn phòng.
                    any.add(root.join("roomUtilityBill", JoinType.LEFT).get("payer").get("id").in(studentIds));
                }
                predicates.add(cb.or(any.toArray(Predicate[]::new)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Tìm theo MSSV / họ tên: trả về id sinh viên khớp. */
    private List<String> studentsMatching(String keyword) {
        String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        return students.findAll((root, query, cb) -> cb.or(
                        cb.like(cb.lower(root.<String>get("studentCode")), like),
                        cb.like(cb.lower(root.<String>get("fullName")), like)))
                .stream().map(Student::getId).toList();
    }

    /** Bổ sung thông tin đơn/hóa đơn/sinh viên cho một trang giao dịch. */
    private Page<SepayReconciliationResponse> enrich(Page<SepayTransaction> page) {
        return new PageImpl<>(enrich(page.getContent()), page.getPageable(), page.getTotalElements());
    }

    /** Bổ sung thông tin đơn/hóa đơn/sinh viên cho các giao dịch (truy vấn theo lô). */
    private List<SepayReconciliationResponse> enrich(List<SepayTransaction> rows) {
        List<String> attemptIds = rows.stream().map(SepayTransaction::getAttemptId).filter(Objects::nonNull)
                .distinct().toList();
        Map<String, Long> expectedByAttempt = new HashMap<>();
        attempts.findAllById(attemptIds)
                .forEach(attempt -> expectedByAttempt.put(attempt.getId(), attempt.getAmountVnd()));
        billAttempts.findAllById(attemptIds)
                .forEach(attempt -> expectedByAttempt.put(attempt.getId(), attempt.getAmountVnd()));
        // Người trả tiền điện nước = sinh viên tạo mã QR khớp giao dịch (lượt thanh toán của phòng).
        Map<String, String> roomPayerByAttempt = new HashMap<>();
        if (roomAttempts != null) {
            roomAttempts.findAllById(attemptIds).forEach(a -> {
                expectedByAttempt.put(a.getId(), a.getAmountVnd());
                if (a.studentId() != null) roomPayerByAttempt.put(a.getId(), a.studentId());
            });
        }
        var roomById = roomBills==null ? Map.<String,RoomUtilityBill>of() : roomBills.findAllById(rows.stream().map(SepayTransaction::roomUtilityBillId).filter(Objects::nonNull).distinct().toList()).stream().collect(Collectors.toMap(RoomUtilityBill::getId,Function.identity()));
        Map<String, Registration> registrationById = registrations.findAllById(
                        rows.stream().map(SepayTransaction::registrationId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Registration::getId, Function.identity()));
        Map<String, Bill> billById = bills.findAllById(
                        rows.stream().map(SepayTransaction::billId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Bill::getId, Function.identity()));
        List<String> studentIds = Stream.of(
                        registrationById.values().stream().map(Registration::studentId),
                        billById.values().stream().map(Bill::studentId),
                        roomPayerByAttempt.values().stream(),
                        roomById.values().stream().map(RoomUtilityBill::paidById))
                .flatMap(Function.identity())
                .filter(Objects::nonNull)
                .distinct().toList();
        Map<String, Student> studentById = directory.students(studentIds);
        Map<String, Registration> placements = directory.placements(
                billById.values().stream().map(Bill::studentId).distinct().toList());
        locations.prefetch(java.util.stream.Stream.concat(registrationById.values().stream(), placements.values().stream()).map(Registration::getLocationSnapshot).toList());
        return rows.stream().map(tx -> {
            var roomBill=roomById.get(tx.roomUtilityBillId());
            Registration registration = registrationById.get(tx.registrationId());
            Bill bill = billById.get(tx.billId());
            String studentId = registration != null ? registration.studentId()
                    : bill != null ? bill.studentId()
                    : roomBill == null ? null
                    : roomPayerByAttempt.getOrDefault(tx.getAttemptId(), roomBill.paidById());
            Student student = studentId == null ? null : studentById.get(studentId);
            Registration placement = registration != null ? registration
                    : roomBill != null || studentId == null ? null : placements.get(studentId);
            String buildingName = roomBill != null
                    ? roomBill.getRoom() == null || roomBill.getRoom().getBuilding() == null ? null
                            : roomBill.getRoom().getBuilding().getName()
                    : placement == null ? null : locations.building(placement.getLocationSnapshot()).getName();
            String title = bill != null ? bill.getTitle()
                    : registration == null ? null : "Phí đăng ký KTX phòng " + registration.getRoom().getCode();
            return new SepayReconciliationResponse(
                    tx.getId(),
                    tx.getTransactionDate(),
                    tx.getReceivedAt(),
                    tx.getGateway(),
                    tx.getCode(),
                    tx.getContent(),
                    tx.getReferenceCode(),
                    tx.getTransferAmount() == null ? 0 : tx.getTransferAmount(),
                    expectedByAttempt.get(tx.getAttemptId()),
                    tx.getProcessingStatus().name(),
                    tx.getReviewReason() == null ? null : tx.getReviewReason().name(),
                    roomBill!=null ? "ROOM_UTILITY" : tx.billId() != null ? "BILL" : "REGISTRATION",
                    tx.registrationId(),
                    roomBill==null ? tx.billId() : roomBill.getId(),
                    roomBill==null ? title : "Điện nước phòng "+roomBill.getRoomCode(),
                    student == null ? null : student.getStudentCode(),
                    student == null ? null : student.getFullName(),
                    roomBill!=null ? roomBill.getRoomCode() : placement == null ? null : placement.getRoom().getCode(),
                    buildingName,
                    tx.getResolvedBy(),
                    tx.getResolvedAt(),
                    tx.getResolutionNote());
        }).toList();
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc. */
    private SepayTransactionStatus parseStatus(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value)) return null;
        try {
            SepayTransactionStatus status = SepayTransactionStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
            if (status == SepayTransactionStatus.IGNORED) throw new IllegalArgumentException();
            return status;
        } catch (IllegalArgumentException error) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái đối soát không hợp lệ");
        }
    }
}
