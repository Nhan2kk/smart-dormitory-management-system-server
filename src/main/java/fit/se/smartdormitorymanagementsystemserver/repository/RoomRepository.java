package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomRepository
        extends JpaRepository<Room, String>, JpaSpecificationExecutor<Room> {
    @org.springframework.data.jpa.repository.Query("select item.id,item.code from Room item order by item.code")
    java.util.List<Object[]> findRepresentativeFilterOptions();

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Room r where r.id = :id")
    java.util.Optional<Room> findUtilityLockedById(@org.springframework.data.repository.query.Param("id") String id);

    List<Room> findByBuildingId(String buildingId);

    List<Room> findByFloorId(String floorId);

    long countByBuildingId(String buildingId);

    long countByFloorId(String floorId);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    java.util.Optional<Room> findByCodeIgnoreCase(String code);
}

