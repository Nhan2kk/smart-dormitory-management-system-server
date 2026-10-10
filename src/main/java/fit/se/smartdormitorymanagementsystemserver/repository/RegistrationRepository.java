package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import java.util.Collection;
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

    List<Registration> findByStatusIn(List<RegistrationStatus> statuses);

    List<Registration> findByStudentIdIn(Collection<String> studentIds);

    List<Registration> findByStudentIdAndStatusIn(String studentId, List<RegistrationStatus> statuses);

    boolean existsByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    boolean existsByCampaignId(String campaignId);

    long countByCampaignIdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    long countByCampaignIdAndCohortAndStatusIn(String campaignId, String cohort, List<RegistrationStatus> statuses);

    long countByCampaignIdAndBuildingIdAndStatusIn(
            String campaignId, String buildingId, List<RegistrationStatus> statuses);

    /** Đơn đang chiếm suất theo [cohort, buildingId, status] — gom nhóm để thống kê đợt bằng 1 truy vấn. */
    @Query("select registration.cohort, registration.building.id, registration.status, count(registration) "
            + "from Registration registration where registration.campaign.id = :campaignId "
            + "and registration.status in :statuses "
            + "group by registration.cohort, registration.building.id, registration.status")
    List<Object[]> countOccupyingByCampaign(
            @Param("campaignId") String campaignId, @Param("statuses") List<RegistrationStatus> statuses);

    List<Registration> findByStatusAndPaymentDeadlineBefore(
            RegistrationStatus status, OffsetDateTime deadline, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select registration from Registration registration where registration.id = :id")
    Optional<Registration> findLockedById(@Param("id") String id);
}
