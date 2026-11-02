package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import java.util.List;

/** Truy vấn đọc nhật ký, chịu được dữ liệu cũ (xem {@link AuditLogDocumentSanitizer}). */
public interface AuditLogReadRepository {
    /** 100 bản ghi đầu tiên theo , sắp theo occurredAt giảm dần. */
    List<AuditLog> findTop100ByOrderByOccurredAtDesc();

    /** 100 bản ghi đầu tiên theo category, sắp theo occurredAt giảm dần. */
    List<AuditLog> findTop100ByCategoryOrderByOccurredAtDesc(String category);
}
