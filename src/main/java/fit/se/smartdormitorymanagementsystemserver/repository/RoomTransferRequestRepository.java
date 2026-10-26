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

public interface RoomTransferRequestRepository
        extends JpaRepository<RoomTransferRequest, String>, JpaSpecificationExecutor<RoomTransferRequest> {
    Page<RoomTransferRequest> findByStudent_Id(String studentId, Pageable pageable);

    boolean existsByStudent_IdAndStatus(String studentId, RoomTransferStatus status);

    boolean existsByStudent_IdAndStatusIn(String studentId, Collection<RoomTransferStatus> statuses);

    boolean existsByOriginCheckInId(String originCheckInId);

    List<RoomTransferRequest> findByStatusAndSettlementDueAtBefore(
            RoomTransferStatus status, OffsetDateTime deadline, Pageable pageable);
}
