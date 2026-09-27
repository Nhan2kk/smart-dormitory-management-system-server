package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface IotIncidentRepository extends JpaRepository<IotIncident, String>, JpaSpecificationExecutor<IotIncident> {
    Optional<IotIncident> findByEventId(String eventId);

    List<IotIncident> findByRoomCodeAndStatus(String roomCode, IotIncidentStatus status);

    List<IotIncident> findByRoomCodeAndStatusIn(String roomCode, List<IotIncidentStatus> statuses);

    Page<IotIncident> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<IotIncident> findByStatusOrderByCreatedAtDesc(IotIncidentStatus status, Pageable pageable);

    Page<IotIncident> findByRoomCodeOrderByCreatedAtDesc(String roomCode, Pageable pageable);

    long countByStatus(IotIncidentStatus status);
}
