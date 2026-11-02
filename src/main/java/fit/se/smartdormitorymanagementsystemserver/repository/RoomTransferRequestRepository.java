package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu yêu cầu chuyển phòng (PostgreSQL). */
public interface RoomTransferRequestRepository
        extends JpaRepository<RoomTransferRequest, String>, JpaSpecificationExecutor<RoomTransferRequest> {
    /** Các bản ghi theo student.id. */
    Page<RoomTransferRequest> findByStudent_Id(String studentId, Pageable pageable);

    /** Có bản ghi nào theo student.id và status. */
    boolean existsByStudent_IdAndStatus(String studentId, RoomTransferStatus status);

    /** Có bản ghi nào theo student.id và status thuộc danh sách. */
    boolean existsByStudent_IdAndStatusIn(String studentId, Collection<RoomTransferStatus> statuses);

    /** Có bản ghi nào theo originCheckInId. */
    boolean existsByOriginCheckInId(String originCheckInId);

    /** Các bản ghi theo status và settlementDueAt trước tham số. */
    List<RoomTransferRequest> findByStatusAndSettlementDueAtBefore(
            RoomTransferStatus status, OffsetDateTime deadline, Pageable pageable);
}
