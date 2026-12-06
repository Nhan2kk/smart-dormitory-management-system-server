package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentLedgerSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.ReceivableResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerService;
import org.springframework.stereotype.Component;

/** Tìm khoản thu (đã/chưa thanh toán) theo mã khoản thu, mã hoặc tên sinh viên. */
@Component
public class ReceivableSearchProvider implements GlobalSearchProvider {
    private final PaymentLedgerService ledgerService;

    /** Tạo provider dùng sổ thu. */
    public ReceivableSearchProvider(PaymentLedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @Override
    public String type() {
        return "receivables";
    }

    @Override
    public String permission() {
        return PermissionCodes.BILL_READ;
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var request = new PaymentLedgerSearchRequest(0, limit, keyword, null, null, null, null, null, null, null, null);
        var page = ledgerService.searchReceivables(request);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(ReceivableResponse receivable) {
        return new GlobalSearchItem(
                receivable.code(),
                receivable.code(),
                SearchText.join(receivable.studentCode(), receivable.studentName(), receivable.room()),
                receivable.status(),
                receivable.amount());
    }
}
