package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationRepository
        extends JpaRepository<Registration, String>, JpaSpecificationExecutor<Registration> {
    Optional<Registration> findFirstByStudent_IdOrderByCreatedAtDesc(String studentId);

    List<Registration> findByStatusIn(List<RegistrationStatus> statuses);

    List<Registration> findByStudent_IdIn(Collection<String> studentIds);

    List<Registration> findByStudent_IdAndStatusIn(String studentId, List<RegistrationStatus> statuses);

    boolean existsByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    /** Ràng buộc 1 đơn / giường / đợt (gọi khi đang giữ khóa bản ghi đợt). */
    boolean existsByBedIdAndCampaign_IdAndStatusIn(String bedId, String campaignId, List<RegistrationStatus> statuses);

    List<Registration> findByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    List<Registration> findByCampaign_IdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    /** Đơn theo kỳ đã duyệt, tới ngày bắt đầu ở nhưng chưa bàn giao giường. */
    @Query("select registration from Registration registration where registration.status = :status "
            + "and registration.pricingPeriod is null and registration.stayStartDate is not null "
            + "and registration.stayStartDate <= :today and registration.bedHandedOverAt is null")
    List<Registration> findDueForBedHandover(
            @Param("status") RegistrationStatus status, @Param("today") java.time.LocalDate today);

    boolean existsByCampaign_Id(String campaignId);

    long countByCampaign_IdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    long countByCampaign_IdAndCohortAndStatusIn(String campaignId, String cohort, List<RegistrationStatus> statuses);

    long countByCampaign_IdAndBuildingIdAndStatusIn(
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
