package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomTransferRequestRepository
        extends JpaRepository<RoomTransferRequest, String>, JpaSpecificationExecutor<RoomTransferRequest> {
    Page<RoomTransferRequest> findByStudentId(String studentId, Pageable pageable);

    boolean existsByStudentIdAndStatus(String studentId, RoomTransferStatus status);

    boolean existsByOriginCheckInId(String originCheckInId);
}
