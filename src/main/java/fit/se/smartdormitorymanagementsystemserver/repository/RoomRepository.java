package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu phòng (PostgreSQL). */
public interface RoomRepository
        extends JpaRepository<Room, String>, JpaSpecificationExecutor<Room> {
    @Override
    @EntityGraph(attributePaths = {"floor", "floor.building"})
    Page<Room> findAll(Specification<Room> specification, Pageable pageable);

    /** Keep the old column consistent when a floor is moved to another building. */
    @Modifying(flushAutomatically = true)
    @Query("update Room room set room.legacyBuildingId = :buildingId where room.floor.id = :floorId")
    int synchronizeLegacyBuilding(@Param("floorId") String floorId, @Param("buildingId") String buildingId);

    /** Id và mã các phòng cho ô lọc màn hình chọn trưởng phòng. */
    @Query("select item.id,item.code from Room item order by item.code")
    List<Object[]> findRepresentativeFilterOptions();

    /** Phòng theo id, khóa ghi để chốt/phát hành điện nước không chạy trùng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findUtilityLockedById(@Param("id") String id);

    /** Các bản ghi theo buildingId. */
    @EntityGraph(attributePaths = {"floor", "floor.building"})
    List<Room> findByFloor_Building_Id(String buildingId);

    /** Các bản ghi theo floorId. */
    List<Room> findByFloorId(String floorId);

    /** Đếm bản ghi theo buildingId. */
    long countByFloor_Building_Id(String buildingId);

    /** Đếm bản ghi theo floorId. */
    long countByFloorId(String floorId);

    /** Có bản ghi nào theo code (không phân biệt hoa thường). */
    boolean existsByCodeIgnoreCase(String code);

    /** Có bản ghi nào theo code (không phân biệt hoa thường) và id khác. */
    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    /** Bản ghi theo code (không phân biệt hoa thường). */
    Optional<Room> findByCodeIgnoreCase(String code);
}

