package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    long countByRoomType_Id(String typeId);

    List<Room> findByRoomType_Id(String typeId);

    /** Đồng bộ tên hiển thị (cột type cũ) khi đổi tên loại phòng. */
    @Modifying
    @Query("update Room r set r.type = :name where r.roomType.id = :typeId")
    int syncTypeName(@Param("typeId") String typeId, @Param("name") String name);

    /** Đồng bộ giá mọi phòng thuộc một loại trong một câu UPDATE. */
    @Modifying
    @Query("update Room r set r.price = :price, r.updatedAt = :now where r.roomType.id = :typeId")
    int syncPriceByType(
            @Param("typeId") String typeId, @Param("price") BigDecimal price, @Param("now") OffsetDateTime now);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    java.util.Optional<Room> findByCodeIgnoreCase(String code);
}

