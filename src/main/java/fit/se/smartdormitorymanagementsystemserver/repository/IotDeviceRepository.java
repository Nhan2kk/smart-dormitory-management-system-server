package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface IotDeviceRepository extends JpaRepository<IotDevice, String>, JpaSpecificationExecutor<IotDevice> {
    Optional<IotDevice> findByDeviceId(String deviceId);
    Optional<IotDevice> findByRoomCode(String roomCode);
    boolean existsByDeviceId(String deviceId);
    boolean existsByDeviceIdAndIdNot(String deviceId, String id);

    long countByStatus(IotDeviceStatus status);
    List<IotDevice> findByBuildingCode(String buildingCode);

    /** Detach a deleted room while retaining device identity and its room-code snapshot. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update IotDevice d set d.room = null where d.room.id = :roomId")
    int releaseRoom(@org.springframework.data.repository.query.Param("roomId") String roomId);
}
