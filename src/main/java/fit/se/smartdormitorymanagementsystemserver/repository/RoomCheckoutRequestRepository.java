package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomCheckoutRequestRepository
        extends JpaRepository<RoomCheckoutRequest, String>, JpaSpecificationExecutor<RoomCheckoutRequest> {
    Page<RoomCheckoutRequest> findByStudent_Id(String studentId, Pageable pageable);

    boolean existsByStudent_IdAndStatus(String studentId, RoomCheckoutStatus status);

    List<RoomCheckoutRequest> findByStudent_IdAndStatus(String studentId, RoomCheckoutStatus status);

    List<RoomCheckoutRequest> findByStatusAndVacatedAtIsNull(RoomCheckoutStatus status);

    List<RoomCheckoutRequest> findByStatusIn(java.util.Collection<RoomCheckoutStatus> statuses);

    /** Yêu cầu trả phòng chưa kết thúc: đang xử lý (chờ tiếp nhận / kiểm tra / tất toán) hoặc đã duyệt nhưng sinh viên chưa dọn đi. */
    @Query("select count(r) > 0 from RoomCheckoutRequest r where r.student.id = :studentId and ("
            + "r.status in (fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.PENDING, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTION_SCHEDULED, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTED, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.AWAITING_SETTLEMENT) or "
            + "(r.status = fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.APPROVED "
            + "and r.vacatedAt is null))")
    boolean existsActiveByStudent_Id(@Param("studentId") String studentId);

    boolean existsByStudent_IdAndRequestTypeAndExpectedCheckoutDate(
            String studentId, fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType requestType,
            java.time.LocalDate expectedCheckoutDate);

    /** Yêu cầu Hết kỳ đã tới/quá ngày trả phòng mà BQL chưa kiểm tra (chờ tiếp nhận / đã hẹn kiểm tra). */
    @Query("select r from RoomCheckoutRequest r where r.requestType = "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType.TERM_END "
            + "and r.status in (fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.PENDING, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTION_SCHEDULED) "
            + "and r.expectedCheckoutDate <= :date order by r.expectedCheckoutDate asc")
    List<RoomCheckoutRequest> findUninspectedTermEndDueBy(@Param("date") java.time.LocalDate date);
}
