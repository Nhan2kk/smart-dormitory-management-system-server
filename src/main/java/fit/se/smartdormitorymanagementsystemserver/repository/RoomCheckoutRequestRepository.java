package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu yêu cầu trả phòng (PostgreSQL). */
public interface RoomCheckoutRequestRepository
        extends JpaRepository<RoomCheckoutRequest, String>, JpaSpecificationExecutor<RoomCheckoutRequest> {
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "bed", "bed.room"})
    java.util.Optional<RoomCheckoutRequest> findById(String id);

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "bed", "bed.room"})
    org.springframework.data.domain.Page<RoomCheckoutRequest> findAll(org.springframework.data.jpa.domain.Specification<RoomCheckoutRequest> specification, org.springframework.data.domain.Pageable pageable);

    /** Các bản ghi theo student.id. */
    Page<RoomCheckoutRequest> findByStudent_Id(String studentId, Pageable pageable);

    /** Có bản ghi nào theo student.id và status. */
    boolean existsByStudent_IdAndStatus(String studentId, RoomCheckoutStatus status);

    /** Các bản ghi theo student.id và status. */
    List<RoomCheckoutRequest> findByStudent_IdAndStatus(String studentId, RoomCheckoutStatus status);

    /** Các bản ghi theo status và vacatedAt là null. */
    List<RoomCheckoutRequest> findByStatusAndVacatedAtIsNull(RoomCheckoutStatus status);

    /** Các bản ghi theo status thuộc danh sách. */
    List<RoomCheckoutRequest> findByStatusIn(Collection<RoomCheckoutStatus> statuses);

    /** Yêu cầu trả phòng chưa kết thúc: đang xử lý (chờ tiếp nhận / kiểm tra / tất toán) hoặc đã duyệt nhưng sinh viên chưa dọn đi. */
    @Query("select count(r) > 0 from RoomCheckoutRequest r where r.student.id = :studentId and ("
            + "r.status in (fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.PENDING, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTION_SCHEDULED, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTED, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.AWAITING_SETTLEMENT) or "
            + "(r.status = fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.APPROVED "
            + "and r.vacatedAt is null))")
    boolean existsActiveByStudent_Id(@Param("studentId") String studentId);

    /** Có bản ghi nào theo student.id và requestType và expectedCheckoutDate. */
    boolean existsByStudent_IdAndRequestTypeAndExpectedCheckoutDate(
            String studentId, RoomCheckoutRequestType requestType,
            LocalDate expectedCheckoutDate);

    /** Yêu cầu Hết kỳ đã tới/quá ngày trả phòng mà BQL chưa kiểm tra (chờ tiếp nhận / đã hẹn kiểm tra). */
    @Query("select r from RoomCheckoutRequest r where r.requestType = "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType.TERM_END "
            + "and r.status in (fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.PENDING, "
            + "fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus.INSPECTION_SCHEDULED) "
            + "and r.expectedCheckoutDate <= :date order by r.expectedCheckoutDate asc")
    List<RoomCheckoutRequest> findUninspectedTermEndDueBy(@Param("date") LocalDate date);
}
