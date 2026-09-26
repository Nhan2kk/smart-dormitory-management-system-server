package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomRepository
        extends JpaRepository<Room, String>, JpaSpecificationExecutor<Room> {
    List<Room> findByBuildingId(String buildingId);

    List<Room> findByFloorId(String floorId);

    long countByBuildingId(String buildingId);

    long countByFloorId(String floorId);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    java.util.Optional<Room> findByCodeIgnoreCase(String code);
}

