package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationCampaignRepository
        extends JpaRepository<RegistrationCampaign, String>, JpaSpecificationExecutor<RegistrationCampaign> {
    @org.springframework.data.jpa.repository.Query("select item.id,item.code,item.name from RegistrationCampaign item order by item.code")
    java.util.List<Object[]> findRepresentativeFilterOptions();

    Optional<RegistrationCampaign> findByCode(String code);

    boolean existsByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select campaign from RegistrationCampaign campaign where campaign.id = :id")
    Optional<RegistrationCampaign> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null and campaign.closedEarlyAt is null
              and campaign.registrationStart <= :now and campaign.registrationEnd > :now
            order by campaign.registrationEnd asc
            """)
    List<RegistrationCampaign> findOpen(@Param("now") OffsetDateTime now);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null and campaign.closedEarlyAt is null
              and campaign.registrationStart > :now
            order by campaign.registrationStart asc
            """)
    List<RegistrationCampaign> findUpcoming(@Param("now") OffsetDateTime now);

    /** Đợt chưa hủy có kỳ lưu trú giao với [start, end] (dùng cho RB04, lọc phạm vi tòa ở service). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayStartDate is not null and campaign.stayEndDate is not null
              and campaign.stayStartDate <= :end and campaign.stayEndDate >= :start
            """)
    List<RegistrationCampaign> findStayTermOverlapping(
            @Param("start") java.time.LocalDate start, @Param("end") java.time.LocalDate end);

    /** Đợt chưa hủy có kỳ bắt đầu từ ngày {@code from} trở đi (ứng viên "đợt kế tiếp"). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayStartDate is not null and campaign.stayStartDate >= :from
            """)
    List<RegistrationCampaign> findStayTermStartingFrom(@Param("from") java.time.LocalDate from);

    /** Đợt chưa hủy có ngày kết thúc kỳ trong [from, to]. */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayEndDate is not null and campaign.stayEndDate between :from and :to
            order by campaign.stayEndDate asc
            """)
    List<RegistrationCampaign> findStayTermEndingBetween(
            @Param("from") java.time.LocalDate from, @Param("to") java.time.LocalDate to);
}
