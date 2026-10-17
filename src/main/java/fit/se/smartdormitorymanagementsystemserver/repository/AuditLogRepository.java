package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AuditLog;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Ghi dùng MongoRepository; đọc danh sách đi qua {@link AuditLogReadRepository} để chịu được nhật ký cũ. */
public interface AuditLogRepository extends MongoRepository<AuditLog, String>, AuditLogReadRepository {}
