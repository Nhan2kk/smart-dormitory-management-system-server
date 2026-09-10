package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomCheckoutRequestRepository
        extends JpaRepository<RoomCheckoutRequest, String>, JpaSpecificationExecutor<RoomCheckoutRequest> {
    Page<RoomCheckoutRequest> findByStudentId(String studentId, Pageable pageable);

    boolean existsByStudentIdAndStatus(String studentId, RoomCheckoutStatus status);
}
