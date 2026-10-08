package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomTransferRequestRepository
        extends JpaRepository<RoomTransferRequest, String>, JpaSpecificationExecutor<RoomTransferRequest> {
    Page<RoomTransferRequest> findByStudentId(String studentId, Pageable pageable);

    boolean existsByStudentIdAndStatus(String studentId, RoomTransferStatus status);

    boolean existsByStudentIdAndStatusIn(String studentId, Collection<RoomTransferStatus> statuses);

    boolean existsByOriginCheckInId(String originCheckInId);

    List<RoomTransferRequest> findByStatusAndSettlementDueAtBefore(
            RoomTransferStatus status, OffsetDateTime deadline, Pageable pageable);
}
