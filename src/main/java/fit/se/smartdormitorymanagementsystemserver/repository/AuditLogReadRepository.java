package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import java.util.List;

/** Truy vấn đọc nhật ký, chịu được dữ liệu cũ (xem {@link AuditLogDocumentSanitizer}). */
public interface AuditLogReadRepository {
    List<AuditLog> findTop100ByOrderByOccurredAtDesc();

    List<AuditLog> findTop100ByCategoryOrderByOccurredAtDesc(String category);
}
