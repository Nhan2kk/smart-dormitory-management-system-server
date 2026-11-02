package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu tệp đính kèm (PostgreSQL). */
public interface AttachmentRepository extends JpaRepository<Attachment, String> {}
