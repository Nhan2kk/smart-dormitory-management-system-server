package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.HashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Kiểm tra chứng từ hoàn trả tiền (ảnh chuyển khoản / biên lai) — dùng chung cho chuyển phòng và trả phòng. */
@Component
public class RefundProofSupport {
    static final int MAX_PROOFS = 5;
    static final int MAX_NOTE_LENGTH = 300;

    private final AttachmentService attachmentService;

    /** Tạo bộ kiểm tra chứng từ hoàn trả. */
    public RefundProofSupport(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    /** Tối đa 5 chứng từ, không trùng, phải tồn tại. Không kiểm tra loại tệp (POST /attachments nhận mọi loại). */
    public void validateProofs(List<String> ids) {
        if (ids.size() > MAX_PROOFS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ được đính kèm tối đa 5 chứng từ hoàn trả");
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách chứng từ hoàn trả bị trùng");
        }
        if (ids.stream().anyMatch(id -> id == null || id.isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mã chứng từ hoàn trả không hợp lệ");
        }
        attachmentService.validateExists(ids);
    }

    /** Ghi chú hoàn trả tối đa 300 ký tự. */
    public void validateNote(String refundNote) {
        if (refundNote != null && refundNote.trim().length() > MAX_NOTE_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ghi chú hoàn trả tối đa 300 ký tự");
        }
    }

    /** Nối ghi chú hoàn trả vào processedNote: "<note duyệt> | Hoàn trả: <note>" (hoặc chỉ "Hoàn trả: <note>"). */
    public String appendNote(String currentProcessedNote, String refundNote) {
        if (refundNote == null || refundNote.isBlank()) {
            return currentProcessedNote;
        }
        String text = "Hoàn trả: " + refundNote.trim();
        return currentProcessedNote == null || currentProcessedNote.isBlank()
                ? text
                : currentProcessedNote + " | " + text;
    }
}
