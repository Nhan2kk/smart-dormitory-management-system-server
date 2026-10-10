package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayReconciliationSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentStudentDirectory;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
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
    private final SepayTransactionRepository transactions;
    private final RegistrationPaymentAttemptRepository attempts;
    private final RegistrationRepository registrations;
    private final StudentRepository students;
    private final PaymentStudentDirectory directory;
    private final CurrentUserService currentUser;
    private final AuditLogService audit;

    public SepayReconciliationService(SepayTransactionRepository transactions,
            RegistrationPaymentAttemptRepository attempts, RegistrationRepository registrations,
            StudentRepository students, PaymentStudentDirectory directory, CurrentUserService currentUser,
            AuditLogService audit) {
        this.transactions = transactions;
        this.attempts = attempts;
        this.registrations = registrations;
        this.students = students;
        this.directory = directory;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<SepayReconciliationResponse> search(Integer page, Integer size, String status, String keyword) {
        currentUser.requireStaff();
        int pageIndex = page == null ? 0 : page;
        int pageSize = size == null ? 20 : size;
        if (pageIndex < 0 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        Page<SepayTransaction> found = transactions.findAll(
                specification(parseStatus(status), keyword),
                PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.DESC, "receivedAt")));
        return PageResponse.from(enrich(found));
    }

    @Transactional(readOnly = true)
    public SepayReconciliationSummaryResponse summary() {
        currentUser.requireStaff();
        return new SepayReconciliationSummaryResponse(
                transactions.countByAttemptIdIsNotNull(),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.MATCHED),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.REVIEW_REQUIRED),
                transactions.countByAttemptIdIsNotNullAndProcessingStatus(SepayTransactionStatus.RESOLVED));
    }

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

    private Specification<SepayTransaction> specification(SepayTransactionStatus status, String keyword) {
        List<String> registrationIds = keyword == null || keyword.isBlank() ? List.of() : registrationsOfStudents(keyword);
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
                        cb.like(cb.lower(root.<String>get("registrationId")), like)));
                if (keyword.trim().chars().allMatch(Character::isDigit)) {
                    any.add(cb.equal(root.get("id"), Long.parseLong(keyword.trim())));
                }
                if (!registrationIds.isEmpty()) any.add(root.get("registrationId").in(registrationIds));
                predicates.add(cb.or(any.toArray(Predicate[]::new)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Tìm theo MSSV / họ tên: đổi sang danh sách đơn đăng ký của các sinh viên khớp. */
    private List<String> registrationsOfStudents(String keyword) {
        String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        List<String> studentIds = students.findAll((root, query, cb) -> cb.or(
                        cb.like(cb.lower(root.<String>get("studentCode")), like),
                        cb.like(cb.lower(root.<String>get("fullName")), like)))
                .stream().map(Student::getId).toList();
        if (studentIds.isEmpty()) return List.of();
        return registrations.findByStudentIdIn(studentIds).stream().map(Registration::getId).toList();
    }

    private Page<SepayReconciliationResponse> enrich(Page<SepayTransaction> page) {
        return new PageImpl<>(enrich(page.getContent()), page.getPageable(), page.getTotalElements());
    }

    private List<SepayReconciliationResponse> enrich(List<SepayTransaction> rows) {
        Map<String, RegistrationPaymentAttempt> attemptById = attempts.findAllById(
                        rows.stream().map(SepayTransaction::getAttemptId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(RegistrationPaymentAttempt::getId, Function.identity()));
        Map<String, Registration> registrationById = registrations.findAllById(
                        rows.stream().map(SepayTransaction::getRegistrationId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Registration::getId, Function.identity()));
        Map<String, Student> studentById = directory.students(
                registrationById.values().stream().map(Registration::getStudentId).distinct().toList());
        return rows.stream().map(tx -> {
            RegistrationPaymentAttempt attempt = attemptById.get(tx.getAttemptId());
            Registration registration = registrationById.get(tx.getRegistrationId());
            Student student = registration == null ? null : studentById.get(registration.getStudentId());
            return new SepayReconciliationResponse(
                    tx.getId(),
                    tx.getTransactionDate(),
                    tx.getReceivedAt(),
                    tx.getGateway(),
                    tx.getCode(),
                    tx.getContent(),
                    tx.getReferenceCode(),
                    tx.getTransferAmount() == null ? 0 : tx.getTransferAmount(),
                    attempt == null ? null : attempt.getAmountVnd(),
                    tx.getProcessingStatus().name(),
                    tx.getReviewReason() == null ? null : tx.getReviewReason().name(),
                    tx.getRegistrationId(),
                    student == null ? null : student.getStudentCode(),
                    student == null ? null : student.getFullName(),
                    registration == null ? null : registration.getRoom().getCode(),
                    registration == null ? null : registration.getBuilding().getName(),
                    tx.getResolvedBy(),
                    tx.getResolvedAt(),
                    tx.getResolutionNote());
        }).toList();
    }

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
