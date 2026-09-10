package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, String> {}
