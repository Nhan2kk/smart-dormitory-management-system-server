package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy cập dữ liệu thiết bị IoT (PostgreSQL). */
@Repository
public interface IotDeviceRepository extends JpaRepository<IotDevice, String>, JpaSpecificationExecutor<IotDevice> {
    /** Bản ghi theo deviceId. */
    Optional<IotDevice> findByDeviceId(String deviceId);
    /** Bản ghi theo roomCode. */
    Optional<IotDevice> findByRoomCode(String roomCode);
    /** Có bản ghi nào theo deviceId. */
    boolean existsByDeviceId(String deviceId);
    /** Có bản ghi nào theo deviceId và id khác. */
    boolean existsByDeviceIdAndIdNot(String deviceId, String id);

    /** Đếm bản ghi theo status. */
    long countByStatus(IotDeviceStatus status);
    /** Các bản ghi theo buildingCode. */
    List<IotDevice> findByBuildingCode(String buildingCode);

    /** Detach a deleted room while retaining device identity and its room-code snapshot. */
    @Modifying
    @Query("update IotDevice d set d.room = null where d.room.id = :roomId")
    int releaseRoom(@Param("roomId") String roomId);
}
