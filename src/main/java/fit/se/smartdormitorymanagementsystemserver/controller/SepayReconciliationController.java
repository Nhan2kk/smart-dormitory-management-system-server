package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.SepayTransactionResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.SepayTransactionStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.SepayTransaction;
import fit.se.smartdormitorymanagementsystemserver.repository.SepayTransactionRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/management/payments/sepay-transactions")
public class SepayReconciliationController {
    private final SepayTransactionRepository transactions;
    private final CurrentUserService currentUser;
    private final AuditLogService audit;
    public SepayReconciliationController(SepayTransactionRepository transactions, CurrentUserService currentUser,
            AuditLogService audit) {
        this.transactions = transactions; this.currentUser = currentUser; this.audit = audit;
    }

    public record SearchRequest(Integer page, Integer size, String processingStatus) {}
    public record ResolutionRequest(String note) {}

    @PostMapping("/search")
    @Transactional(readOnly = true)
    public Page<SepayTransactionResponse> search(@RequestBody SearchRequest request) {
        currentUser.requireStaff();
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 20 : request.size();
        if (page < 0 || size < 1 || size > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid pagination");
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "receivedAt"));
        Page<SepayTransaction> found;
        if (request.processingStatus() == null || request.processingStatus().isBlank()) {
            found = transactions.findAll(pageable);
        } else {
            try { found = transactions.findByProcessingStatus(
                    SepayTransactionStatus.valueOf(request.processingStatus()), pageable); }
            catch (IllegalArgumentException error) { throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status"); }
        }
        return found.map(SepayTransactionResponse::from);
    }

    @PostMapping("/{id}/resolution")
    @Transactional
    public SepayTransactionResponse resolve(@PathVariable long id, @RequestBody ResolutionRequest request) {
        currentUser.requireStaff();
        if (request.note() == null || request.note().isBlank())
            throw new ApiException(HttpStatus.BAD_REQUEST, "Resolution note is required");
        var actor = currentUser.getCurrentUser();
        var tx = transactions.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Transaction not found"));
        if (tx.getProcessingStatus() != SepayTransactionStatus.REVIEW_REQUIRED)
            throw new ApiException(HttpStatus.CONFLICT, "Transaction is not awaiting review");
        tx.setProcessingStatus(SepayTransactionStatus.RESOLVED);
        tx.setResolvedBy(actor.getUsername());
        tx.setResolvedAt(OffsetDateTime.now(ZoneOffset.UTC));
        tx.setResolutionNote(request.note().trim());
        transactions.save(tx);
        audit.recordSuccessAfterCommit(AuditLogService.REGISTRATION_CATEGORY, "DOI_SOAT_SEPAY",
                "Đối soát giao dịch SePay", "SEPAY_TRANSACTION", String.valueOf(id), String.valueOf(id),
                Map.of("status", "REVIEW_REQUIRED"), Map.of("status", "RESOLVED"), actor,
                Map.of("note", request.note().trim()));
        return SepayTransactionResponse.from(tx);
    }
}
