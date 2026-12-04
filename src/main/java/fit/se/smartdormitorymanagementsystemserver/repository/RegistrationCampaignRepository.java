package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu đợt đăng ký (PostgreSQL). */
public interface RegistrationCampaignRepository
        extends JpaRepository<RegistrationCampaign, String>, JpaSpecificationExecutor<RegistrationCampaign> {
    /** Id và tên các đợt đăng ký cho ô lọc màn hình chọn trưởng phòng. */
    @Query("select item.id,item.code,item.name from RegistrationCampaign item order by item.code")
    List<Object[]> findRepresentativeFilterOptions();

    /** Bản ghi theo code. */
    Optional<RegistrationCampaign> findByCode(String code);

    /** Có bản ghi nào theo code. */
    boolean existsByCode(String code);

    /** Đợt đăng ký theo id, khóa ghi để cập nhật chỉ tiêu an toàn khi đăng ký đồng thời. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select campaign from RegistrationCampaign campaign where campaign.id = :id")
    Optional<RegistrationCampaign> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null and campaign.closedEarlyAt is null
              and campaign.registrationStart <= :now and campaign.registrationEnd > :now
            order by campaign.registrationEnd asc
            /** Các đợt đang mở đăng ký tại thời điểm cho trước (chưa hủy, chưa đóng sớm), hạn gần nhất trước. */
            """)
    List<RegistrationCampaign> findOpen(@Param("now") OffsetDateTime now);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null and campaign.closedEarlyAt is null
              and campaign.registrationStart > :now
            order by campaign.registrationStart asc
            /** Các đợt sắp mở đăng ký (chưa hủy, chưa đóng sớm), mở sớm nhất trước. */
            """)
    List<RegistrationCampaign> findUpcoming(@Param("now") OffsetDateTime now);

    /** Đợt đã đóng đăng ký (chưa hủy) mà kỳ lưu trú chưa kết thúc, đóng gần nhất trước. */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and (campaign.closedEarlyAt is not null or campaign.registrationEnd <= :now)
              and campaign.stayStartDate is not null and campaign.stayEndDate > :today
            order by campaign.registrationEnd desc
            """)
    List<RegistrationCampaign> findClosedBeforeTermEnd(
            @Param("now") OffsetDateTime now, @Param("today") LocalDate today);

    /** Đợt chưa hủy có kỳ lưu trú giao với [start, end] (dùng cho RB04, lọc phạm vi tòa ở service). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayStartDate is not null and campaign.stayEndDate is not null
              and campaign.stayStartDate <= :end and campaign.stayEndDate >= :start
            /** Các đợt chưa hủy có kỳ ở giao với khoảng [start, end]. */
            """)
    List<RegistrationCampaign> findStayTermOverlapping(
            @Param("start") LocalDate start, @Param("end") LocalDate end);

    /** Đợt chưa hủy có kỳ bắt đầu từ ngày {@code from} trở đi (ứng viên "đợt kế tiếp"). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayStartDate is not null and campaign.stayStartDate >= :from
            /** Các đợt chưa hủy có kỳ ở bắt đầu từ ngày cho trước trở đi. */
            """)
    List<RegistrationCampaign> findStayTermStartingFrom(@Param("from") LocalDate from);

    /** Đợt chưa hủy có ngày kết thúc kỳ trong [from, to]. */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.cancelledAt is null
              and campaign.stayEndDate is not null and campaign.stayEndDate between :from and :to
            order by campaign.stayEndDate asc
            /** Các đợt chưa hủy có kỳ ở kết thúc trong khoảng [from, to], kết thúc sớm nhất trước. */
            """)
    List<RegistrationCampaign> findStayTermEndingBetween(
            @Param("from") LocalDate from, @Param("to") LocalDate to);
}
