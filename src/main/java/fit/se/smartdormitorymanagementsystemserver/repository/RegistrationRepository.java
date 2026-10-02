package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import java.util.List;
import java.util.Optional;
import java.time.OffsetDateTime;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface RegistrationRepository
        extends JpaRepository<Registration, String>, JpaSpecificationExecutor<Registration> {
    Optional<Registration> findFirstByStudentIdOrderByCreatedAtDesc(String studentId);

    List<Registration> findByStudentIdAndStatusIn(String studentId, List<RegistrationStatus> statuses);

    boolean existsByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    boolean existsByCampaignId(String campaignId);

    long countByCampaignIdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    List<Registration> findByStatusAndPaymentDeadlineBefore(
            RegistrationStatus status, OffsetDateTime deadline, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select registration from Registration registration where registration.id = :id")
    Optional<Registration> findLockedById(@Param("id") String id);
}
