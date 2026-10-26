package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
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

    /** Sự cố đã có kết luận của nhân viên (để đo độ chính xác thực tế và cho AI học lại). */
    List<IotIncident> findByVerdictIsNotNull();

    List<IotIncident> findByVerdictIn(List<IotIncidentVerdict> verdicts);

    /** Historical incidents survive room removal; their room-code snapshot stays unchanged. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update IotIncident i set i.room = null where i.room.id = :roomId")
    int releaseRoom(@org.springframework.data.repository.query.Param("roomId") String roomId);
}
