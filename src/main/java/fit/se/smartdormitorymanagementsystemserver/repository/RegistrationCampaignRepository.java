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
import org.springframework.data.jpa.repository.Modifying;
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

    /** Mã đợt đã dùng chưa, tính cả đợt đã xóa (cột code là duy nhất trên toàn bảng). */
    @Query(value = "select exists(select 1 from registration_campaigns where code = :code)", nativeQuery = true)
    boolean existsByCode(@Param("code") String code);

    /** Gỡ kỳ lưu trú khỏi các đợt đã xóa, để kỳ chỉ còn đợt đã xóa vẫn xóa được. */
    @Modifying
    @Query(value = "update registration_campaigns set stay_term_id = null "
            + "where stay_term_id = :stayTermId and is_deleted = true", nativeQuery = true)
    int detachDeletedFromStayTerm(@Param("stayTermId") String stayTermId);

    /** Đợt đăng ký theo id, khóa ghi để cập nhật chỉ tiêu an toàn khi đăng ký đồng thời. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select campaign from RegistrationCampaign campaign where campaign.id = :id")
    Optional<RegistrationCampaign> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.closedEarlyAt is null
              and campaign.registrationStart <= :now and campaign.registrationEnd > :now
            order by campaign.registrationEnd asc
            /** Các đợt đang mở đăng ký tại thời điểm cho trước (chưa đóng sớm), hạn gần nhất trước. */
            """)
    List<RegistrationCampaign> findOpen(@Param("now") OffsetDateTime now);

    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.closedEarlyAt is null
              and campaign.registrationStart > :now
            order by campaign.registrationStart asc
            /** Các đợt sắp mở đăng ký (chưa đóng sớm), mở sớm nhất trước. */
            """)
    List<RegistrationCampaign> findUpcoming(@Param("now") OffsetDateTime now);

    /** Đợt đã đóng đăng ký mà kỳ lưu trú chưa kết thúc, đóng gần nhất trước. */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where (campaign.closedEarlyAt is not null or campaign.registrationEnd <= :now)
              and campaign.stayStartDate is not null and campaign.stayEndDate > :today
            order by campaign.registrationEnd desc
            """)
    List<RegistrationCampaign> findClosedBeforeTermEnd(
            @Param("now") OffsetDateTime now, @Param("today") LocalDate today);

    /** Các đợt thuộc kỳ lưu trú {@code stayTermId} (kiểm tra trùng khung đăng ký trong cùng kỳ). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.stayTerm.id = :stayTermId
            """)
    List<RegistrationCampaign> findActiveByStayTerm(@Param("stayTermId") String stayTermId);

    /** Số đợt (không tính đợt đã xóa) thuộc kỳ lưu trú. */
    long countByStayTerm_Id(String stayTermId);

    /** Ngày bắt đầu ở sớm nhất và ngày kết thúc ở muộn nhất của các đợt thuộc kỳ (null nếu không có). */
    @Query("""
            select min(campaign.stayStartDate), max(campaign.stayEndDate) from RegistrationCampaign campaign
            where campaign.stayTerm.id = :stayTermId
            """)
    List<Object[]> findStayRangeOfTerm(@Param("stayTermId") String stayTermId);

    /** Đợt có kỳ bắt đầu từ ngày {@code from} trở đi (ứng viên "đợt kế tiếp"). */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.stayStartDate is not null and campaign.stayStartDate >= :from
            /** Các đợt có kỳ ở bắt đầu từ ngày cho trước trở đi. */
            """)
    List<RegistrationCampaign> findStayTermStartingFrom(@Param("from") LocalDate from);

    /** Đợt có ngày kết thúc kỳ trong [from, to]. */
    @Query("""
            select campaign from RegistrationCampaign campaign
            where campaign.stayEndDate is not null and campaign.stayEndDate between :from and :to
            order by campaign.stayEndDate asc
            /** Các đợt có kỳ ở kết thúc trong khoảng [from, to], kết thúc sớm nhất trước. */
            """)
    List<RegistrationCampaign> findStayTermEndingBetween(
            @Param("from") LocalDate from, @Param("to") LocalDate to);
}
