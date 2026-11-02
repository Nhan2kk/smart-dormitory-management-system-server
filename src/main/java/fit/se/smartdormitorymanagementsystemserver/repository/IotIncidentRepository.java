package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy cập dữ liệu sự cố IoT (PostgreSQL). */
@Repository
public interface IotIncidentRepository extends JpaRepository<IotIncident, String>, JpaSpecificationExecutor<IotIncident> {
    /** Bản ghi theo eventId. */
    Optional<IotIncident> findByEventId(String eventId);

    /** Các bản ghi theo roomCode và status. */
    List<IotIncident> findByRoomCodeAndStatus(String roomCode, IotIncidentStatus status);

    /** Các bản ghi theo roomCode và status thuộc danh sách. */
    List<IotIncident> findByRoomCodeAndStatusIn(String roomCode, List<IotIncidentStatus> statuses);

    /** Các bản ghi theo , sắp theo createdAt giảm dần. */
    Page<IotIncident> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** Các bản ghi theo status, sắp theo createdAt giảm dần. */
    Page<IotIncident> findByStatusOrderByCreatedAtDesc(IotIncidentStatus status, Pageable pageable);

    /** Các bản ghi theo roomCode, sắp theo createdAt giảm dần. */
    Page<IotIncident> findByRoomCodeOrderByCreatedAtDesc(String roomCode, Pageable pageable);

    /** Đếm bản ghi theo status. */
    long countByStatus(IotIncidentStatus status);

    /** Sự cố đã có kết luận của nhân viên (để đo độ chính xác thực tế và cho AI học lại). */
    List<IotIncident> findByVerdictIsNotNull();

    /** Các bản ghi theo verdict thuộc danh sách. */
    List<IotIncident> findByVerdictIn(List<IotIncidentVerdict> verdicts);

    /** Historical incidents survive room removal; their room-code snapshot stays unchanged. */
    @Modifying
    @Query("update IotIncident i set i.room = null where i.room.id = :roomId")
    int releaseRoom(@Param("roomId") String roomId);
}
