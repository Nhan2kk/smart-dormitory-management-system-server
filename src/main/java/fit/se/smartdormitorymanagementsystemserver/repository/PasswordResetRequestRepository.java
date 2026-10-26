package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.PasswordResetRequest;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, String> {
    Optional<PasswordResetRequest> findFirstByUser_IdOrderByCreatedAtDesc(String userId);

    long deleteByExpiresAtBefore(OffsetDateTime cutoff);
}
