package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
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

/** Truy cập dữ liệu đơn đăng ký ở KTX (PostgreSQL). */
public interface RegistrationRepository
        extends JpaRepository<Registration, String>, JpaSpecificationExecutor<Registration> {
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "campaign", "bed", "bed.room", "bed.room.floor", "bed.room.floor.building"})
    java.util.Optional<Registration> findById(String id);

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "campaign", "bed", "bed.room", "bed.room.floor", "bed.room.floor.building"})
    org.springframework.data.domain.Page<Registration> findAll(org.springframework.data.jpa.domain.Specification<Registration> specification, org.springframework.data.domain.Pageable pageable);

    /** Bản ghi đầu tiên theo student.id, sắp theo createdAt giảm dần. */
    Optional<Registration> findFirstByStudent_IdOrderByCreatedAtDesc(String studentId);

    /** Các bản ghi theo status thuộc danh sách. */
    List<Registration> findByStatusIn(List<RegistrationStatus> statuses);

    /** Các bản ghi theo student.id thuộc danh sách. */
    List<Registration> findByStudent_IdIn(Collection<String> studentIds);

    /** Các bản ghi theo student.id và status thuộc danh sách. */
    List<Registration> findByStudent_IdAndStatusIn(String studentId, List<RegistrationStatus> statuses);

    /** Có bản ghi nào theo bedId và status thuộc danh sách. */
    boolean existsByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    /** Ràng buộc 1 đơn / giường / đợt (gọi khi đang giữ khóa bản ghi đợt). */
    boolean existsByBedIdAndCampaign_IdAndStatusIn(String bedId, String campaignId, List<RegistrationStatus> statuses);

    /** Các bản ghi theo bedId và status thuộc danh sách. */
    List<Registration> findByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    /** Các bản ghi theo campaign.id và status thuộc danh sách. */
    List<Registration> findByCampaign_IdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    /** Đơn đang giữ chỗ (theo {@code statuses}) của các đợt thuộc kỳ {@code termId}, trên giường của các tầng cho trước. */
    @Query("select r from Registration r join fetch r.student join fetch r.bed b join fetch b.room rm"
            + " where r.campaign.stayTerm.id = :termId and rm.floor.id in :floorIds and r.status in :statuses")
    List<Registration> findInTermOnFloors(
            @Param("termId") String termId,
            @Param("floorIds") Collection<String> floorIds,
            @Param("statuses") Collection<RegistrationStatus> statuses);

    /** Đơn đang giữ chỗ của các kỳ chưa bắt đầu (ngày bắt đầu kỳ sau {@code today}) trên giường của tầng. */
    @Query("select r from Registration r join fetch r.student join fetch r.campaign c join fetch c.stayTerm t"
            + " where t.startDate > :today and r.bed.room.floor.id = :floorId and r.status in :statuses")
    List<Registration> findInUpcomingTermsOnFloor(
            @Param("floorId") String floorId,
            @Param("today") LocalDate today,
            @Param("statuses") Collection<RegistrationStatus> statuses);

    /** Đơn theo kỳ đã duyệt, tới ngày bắt đầu ở nhưng chưa bàn giao giường. */
    @Query("select registration from Registration registration where registration.status = :status "
            + "and registration.pricingPeriod is null and registration.stayStartDate is not null "
            + "and registration.stayStartDate <= :today and registration.bedHandedOverAt is null")
    List<Registration> findDueForBedHandover(
            @Param("status") RegistrationStatus status, @Param("today") LocalDate today);

    /** Có bản ghi nào theo campaign.id. */
    boolean existsByCampaign_Id(String campaignId);

    /** Đếm bản ghi theo campaign.id và status thuộc danh sách. */
    long countByCampaign_IdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);

    /** Đếm bản ghi theo campaign.id và cohort và status thuộc danh sách. */
    long countByCampaign_IdAndCohortAndStatusIn(String campaignId, String cohort, List<RegistrationStatus> statuses);

    /** Đếm bản ghi theo campaign.id và buildingId và status thuộc danh sách. */
    long countByCampaign_IdAndLocationSnapshot_BuildingIdAndStatusIn(
            String campaignId, String buildingId, List<RegistrationStatus> statuses);

    /** Đơn đang chiếm suất theo [cohort, buildingId, status] — gom nhóm để thống kê đợt bằng 1 truy vấn. */
    @Query("select registration.cohort, registration.locationSnapshot.buildingId, registration.status, count(registration) "
            + "from Registration registration where registration.campaign.id = :campaignId "
            + "and registration.status in :statuses "
            + "group by registration.cohort, registration.locationSnapshot.buildingId, registration.status")
    List<Object[]> countOccupyingByCampaign(
            @Param("campaignId") String campaignId, @Param("statuses") List<RegistrationStatus> statuses);

    /** Các bản ghi theo status và paymentDeadline trước tham số. */
    List<Registration> findByStatusAndPaymentDeadlineBefore(
            RegistrationStatus status, OffsetDateTime deadline, Pageable pageable);

    /** Đơn đăng ký theo id, khóa ghi để xử lý thanh toán/duyệt không bị ghi đè. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select registration from Registration registration where registration.id = :id")
    Optional<Registration> findLockedById(@Param("id") String id);
}
