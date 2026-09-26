package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface IotIncidentRepository extends JpaRepository<IotIncident, String> {
    Optional<IotIncident> findByEventId(String eventId);

    List<IotIncident> findByRoomCodeAndStatus(String roomCode, IotIncidentStatus status);

    List<IotIncident> findByRoomCodeAndStatusIn(String roomCode, List<IotIncidentStatus> statuses);

    Page<IotIncident> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<IotIncident> findByStatusOrderByCreatedAtDesc(IotIncidentStatus status, Pageable pageable);

    Page<IotIncident> findByRoomCodeOrderByCreatedAtDesc(String roomCode, Pageable pageable);

    @Query("SELECT i FROM IotIncident i WHERE " +
           "(:roomCode IS NULL OR LOWER(i.roomCode) = LOWER(:roomCode)) AND " +
           "(:status IS NULL OR i.status = :status) AND " +
           "(:severity IS NULL OR i.severity = :severity) " +
           "ORDER BY i.createdAt DESC")
    Page<IotIncident> searchIncidents(
            @Param("roomCode") String roomCode,
            @Param("status") IotIncidentStatus status,
            @Param("severity") IotIncidentSeverity severity,
            Pageable pageable);

    long countByStatus(IotIncidentStatus status);
}
